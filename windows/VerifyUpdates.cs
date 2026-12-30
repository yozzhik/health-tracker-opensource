using System.IO;
using System.IO.Compression;
using System.Net;
using System.Net.Http;
using System.Security.Cryptography;
using System.Text;
using System.Text.Json;

namespace HeadacheDiary;

internal static class VerifyUpdates
{
    sealed class Fixture : HttpMessageHandler
    {
        internal string Tag = "v0.3.2";
        internal bool Preview, Redirect;
        internal byte[] Payload = [1, 2, 3];
        internal string Digest => Convert.ToHexString(SHA256.HashData(Payload)).ToLowerInvariant();
        internal string? OverrideDigest;
        internal int Downloads;

        protected override Task<HttpResponseMessage> SendAsync(HttpRequestMessage request, CancellationToken token)
        {
            var url = request.RequestUri!.AbsoluteUri;
            var sums = $"{Digest}  {ReleaseUpdater.Zip}\n";
            if (url == ReleaseUpdater.Api)
            {
                var metadata = new {
                    tag_name = Tag, draft = false, prerelease = Preview,
                    assets = new[] {
                        new { name = ReleaseUpdater.Zip, size = Payload.Length, digest = "sha256:" + (OverrideDigest ?? Digest) },
                        new { name = "SHA256SUMS.txt", size = sums.Length, digest = "" }
                    }
                };
                return Task.FromResult(new HttpResponseMessage { Content = new StringContent(JsonSerializer.Serialize(metadata)) });
            }
            var prefix = $"https://github.com/yozzhik/health-tracker-opensource/releases/download/{Tag}/";
            if (Redirect) return Task.FromResult(new HttpResponseMessage(HttpStatusCode.Found) {
                Headers = { Location = new Uri("https://example.invalid/asset") }
            });
            if (url == prefix + "SHA256SUMS.txt")
                return Task.FromResult(new HttpResponseMessage { Content = new StringContent(sums, Encoding.ASCII) });
            if (url != prefix + ReleaseUpdater.Zip) throw new InvalidOperationException("Unexpected request");
            Downloads++;
            return Task.FromResult(new HttpResponseMessage { Content = new ByteArrayContent(Payload) });
        }
    }

    static async Task Reject(Func<Task> action)
    {
        try { await action(); }
        catch (InvalidDataException) { return; }
        throw new InvalidOperationException("Accepted invalid update");
    }

    internal static async Task Run(string output)
    {
        var dir = Directory.CreateDirectory(Path.Combine(output, "update-check")).FullName;
        var fixture = new Fixture();
        using var http = new HttpClient(fixture);
        var updater = new ReleaseUpdater(http);
        var installed = new Version(0, 3, 1, 0);
        var token = CancellationToken.None;
        Task<PortableRelease?> Check() => updater.Check(installed, token);
        foreach (var tag in new[] { "v0.3.1", "v0.3.2-beta", "v0.3.02", "v0.3.65535" })
        {
            fixture.Tag = tag;
            if (tag == "v0.3.1")
            {
                if (await Check() != null) throw new InvalidOperationException("Already current");
            }
            else await Reject(Check);
        }
        fixture.Tag = "v0.3.2";
        fixture.Preview = true;
        await Reject(Check);
        fixture.Preview = false;
        fixture.Redirect = true;
        await Reject(Check);
        fixture.Redirect = false;
        fixture.OverrideDigest = new string('a',64);
        await Reject(Check);
        fixture.OverrideDigest = null;
        var release = await Check() ?? throw new InvalidOperationException("Missing release");
        await Reject(() => updater.Stage(release, new Version(0,3,3,0), dir, token));
        if (fixture.Downloads != 0) throw new InvalidOperationException("Downgrade requested");
        fixture.Payload = [1,2];
        await Reject(() => updater.Stage(release, installed, dir, token));
        fixture.Payload = [3,2,1];
        await Reject(() => updater.Stage(release, installed, dir, token));
        using var buffer = new MemoryStream();
        using (var zip = new ZipArchive(buffer, ZipArchiveMode.Create, true))
            zip.CreateEntry("../escape.txt");
        fixture.Payload = buffer.ToArray();
        release = (await Check())!;
        await Reject(() => updater.Stage(release, installed, dir, token));
        if (Directory.EnumerateFileSystemEntries(dir).Any() || File.Exists(Path.Combine(output,"escape.txt")))
            throw new InvalidOperationException("Update left partial files");
    }
}
