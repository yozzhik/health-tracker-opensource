using System.IO;
using System.IO.Compression;
using System.Net;
using System.Net.Http;
using System.Reflection;
using System.Security.Cryptography;
using System.Text;
using System.Text.Json;
using System.Text.RegularExpressions;

namespace HeadacheDiary;

internal sealed record PortableRelease(int Code, long Size, string Digest)
{
    internal string Tag => $"v0.3.{Code}";
}

// The installed portable folder and the diary are never update destinations.
internal sealed class ReleaseUpdater(HttpClient client)
{
    const string Repo = "yozzhik/health-tracker-opensource";
    internal const string Api = $"https://api.github.com/repos/{Repo}/releases/latest";
    internal const string Zip = "HeadacheDiary-OpenSource-Windows-x64.zip";
    const string Sums = "SHA256SUMS.txt";
    const string App = "HeadacheDiary.OpenSource";
    const long MaxZip = 200L * 1024 * 1024;

    internal static readonly ReleaseUpdater Public = new(new HttpClient(
        new HttpClientHandler { AllowAutoRedirect = false, UseCookies = false }));

    static void Require(bool ok)
    {
        if (!ok) throw new InvalidDataException("Проверка обновления не пройдена.");
    }

    static Uri Asset(string tag, string file) =>
        new($"https://github.com/{Repo}/releases/download/{tag}/{file}");

    async Task Fetch(Uri url, Stream output, long limit, CancellationToken token)
    {
        var current = url;
        for (int attempt = 0; attempt < 5; attempt++)
        {
            using var request = new HttpRequestMessage(HttpMethod.Get, current);
            request.Headers.UserAgent.ParseAdd("HeadacheDiary-OpenSource/Windows");
            using var response = await client.SendAsync(request, HttpCompletionOption.ResponseHeadersRead, token);
            if (response.StatusCode is HttpStatusCode.MovedPermanently or HttpStatusCode.Found or
                HttpStatusCode.SeeOther or HttpStatusCode.TemporaryRedirect or HttpStatusCode.PermanentRedirect)
            {
                Require(url.Host == "github.com" && response.Headers.Location != null);
                current = new Uri(current, response.Headers.Location!);
                Require(current.Scheme == "https" && current.IsDefaultPort && current.UserInfo.Length == 0 &&
                    current.IdnHost is "release-assets.githubusercontent.com" or "objects.githubusercontent.com");
                continue;
            }
            response.EnsureSuccessStatusCode();
            Require(response.StatusCode == HttpStatusCode.OK && !(response.Content.Headers.ContentLength > limit));
            using var stream = await response.Content.ReadAsStreamAsync(token);
            byte[] buffer = new byte[65536];
            int count;
            while ((count = await stream.ReadAsync(buffer, token)) > 0)
            {
                Require(output.Position + count <= limit);
                await output.WriteAsync(buffer.AsMemory(0, count), token);
            }
            return;
        }
        throw new InvalidDataException("Слишком много перенаправлений.");
    }

    public async Task<PortableRelease?> Check(Version installed, CancellationToken token)
    {
        using var metadata = new MemoryStream();
        await Fetch(new Uri(Api), metadata, 1_000_000, token);
        using var json = JsonDocument.Parse(metadata.ToArray());
        var root = json.RootElement;
        Require(!root.GetProperty("draft").GetBoolean() && !root.GetProperty("prerelease").GetBoolean());
        var tag = root.GetProperty("tag_name").GetString() ?? "";
        Require(Regex.IsMatch(tag, @"\Av0\.3\.[1-9][0-9]{0,4}\z"));
        int code = int.Parse(tag.AsSpan(5));
        Require(code <= 65534);
        if (new Version(0, 3, code, 0) <= installed) return null;

        var assets = root.GetProperty("assets").EnumerateArray();
        JsonElement One(string name) => assets.Single(a => a.GetProperty("name").GetString() == name);
        var zip = One(Zip);
        var size = zip.GetProperty("size").GetInt64();
        var length = One(Sums).GetProperty("size").GetInt64();
        Require(size is > 0 and <= MaxZip && length is > 0 and <= 8192);
        using var sums = new MemoryStream();
        await Fetch(Asset(tag, Sums), sums, length, token);
        Require(sums.Length == length);
        var matches = Regex.Matches(Encoding.ASCII.GetString(sums.ToArray()),
            @"(?m)^([a-fA-F0-9]{64})  " + Regex.Escape(Zip) + @"\r?$");
        Require(matches.Count == 1);
        var digest = matches[0].Groups[1].Value;
        Require(string.Equals(zip.GetProperty("digest").GetString(), "sha256:" + digest,
            StringComparison.OrdinalIgnoreCase));
        return new PortableRelease(code, size, digest);
    }

    public async Task<string> Stage(PortableRelease release, Version installed, string parent, CancellationToken token)
    {
        var expected = new Version(0, 3, release.Code, 0);
        Require(release.Code is >= 1 and <= 65534 && expected > installed && release.Size is > 0 and <= MaxZip);
        string destination = Path.Combine(parent, $"{App}-{release.Tag}");
        if (Directory.Exists(destination) || File.Exists(destination))
            throw new IOException("Эта папка уже существует. Выберите другой каталог.");
        var temp = Directory.CreateDirectory(Path.Combine(parent, $".diary-{Guid.NewGuid():N}"));
        try
        {
            string unpacked = Path.Combine(temp.FullName, "portable");
            using (var file = new FileStream(Path.Combine(temp.FullName, Zip), FileMode.CreateNew,
                       FileAccess.ReadWrite, FileShare.None, 65536, FileOptions.Asynchronous))
            {
                await Fetch(Asset(release.Tag, Zip), file, release.Size, token);
                Require(file.Length == release.Size);
                file.Position = 0;
                var hash = Convert.ToHexString(await SHA256.HashDataAsync(file, token));
                Require(hash.Equals(release.Digest, StringComparison.OrdinalIgnoreCase));
                file.Position = 0;
                using var archive = new ZipArchive(file, ZipArchiveMode.Read);
                Require(archive.Entries.Count <= 4096 && archive.Entries.Sum(e => e.Length) <= 512L * 1024 * 1024);
                Require(archive.Entries.All(e => !e.FullName.Contains(':') &&
                    !e.FullName.Split('/', '\\').Contains("..") && !Path.IsPathRooted(e.FullName)));
                archive.ExtractToDirectory(unpacked);
            }
            var identity = AssemblyName.GetAssemblyName(Path.Combine(unpacked, App + ".dll"));
            Require(identity.Name == App && identity.Version == expected &&
                new FileInfo(Path.Combine(unpacked, App + ".exe")).Length > 0);
            token.ThrowIfCancellationRequested();
            Directory.Move(unpacked, destination);
            return destination;
        }
        finally
        {
            try { temp.Delete(true); } catch (IOException) { } catch (UnauthorizedAccessException) { }
        }
    }
}
