using System.IO;
using System.Text.Json;
using System.Text.Json.Nodes;

namespace HeadacheDiary;

internal sealed class Diary
{
    internal static readonly DateTime Epoch = new(1970, 1, 1);
    internal static int Day(DateTime date) => (date.Date - Epoch).Days;
    internal static DateTime Date(JsonNode entry) => Epoch.AddDays(entry["epochDay"]!.GetValue<int>());
    internal static DateTime Time(JsonNode entry) =>
        DateTimeOffset.FromUnixTimeMilliseconds(entry["timeMillis"]!.GetValue<long>()).LocalDateTime;

    internal static double Severity(JsonNode entry) =>
        (entry["intensity"]?.GetValue<int>() ?? 0) / (double)(entry["scaleMax"]?.GetValue<int>() ?? 10);

    internal static JsonObject Empty() => new()
    {
        ["format"] = "headache-diary", ["version"] = 2, ["scaleMax"] = 5,
        ["attacks"] = new JsonArray(), ["medications"] = new JsonArray(),
        ["tests"] = new JsonArray(), ["courses"] = new JsonArray(), ["customTriggers"] = new JsonArray()
    };

    internal static JsonObject Read(string path)
    {
        using var input = File.OpenRead(path);
        // Preserve the previous BOM-based UTF-16 / UTF-32 import fallback.
        int first = input.ReadByte();
        input.Position = 0;
        var root = (first is 0xff or 0xfe or 0
            ? JsonNode.Parse(File.ReadAllText(path))
            : JsonNode.Parse(input))?.AsObject();
        if (root?["format"]?.GetValue<string>() != "headache-diary" ||
            (root["version"]?.GetValue<int>() ?? 1) is < 1 or > 2 ||
            root["attacks"] is not JsonArray attacks)
            throw new InvalidDataException("Выберите резервную копию дневника в формате JSON.");
        foreach (var node in attacks)
        {
            if (node is not JsonObject item || item["epochDay"] == null || item["timeMillis"] == null)
                throw new InvalidDataException("В записи нет даты или времени.");
            _ = Date(item);
            _ = Time(item);
            _ = item["id"]?.GetValue<long>();
            _ = item["note"]?.GetValue<string>();
            _ = item["quick"]?.GetValue<bool>();
            foreach (var key in new[] { "triggers", "symptoms", "painTypes", "locations" })
                if (item[key] != null) _ = item[key]!.AsArray();
            if (item["scaleMax"]?.GetValue<int>() is <= 0 || Severity(item) is < 0 or > 1)
                throw new InvalidDataException("Неверная интенсивность.");
            foreach (var med in item["medications"]?.AsArray() ?? new JsonArray())
                if (med?["name"]?.GetValue<string>() == null)
                    throw new InvalidDataException("У лекарства отсутствует название.");
        }
        foreach (var key in new[] { "medications", "tests", "courses", "customTriggers" })
            if (root[key] != null) _ = root[key]!.AsArray();
        foreach (var course in root["courses"]?.AsArray() ?? new JsonArray())
        {
            if (course?["startDay"] == null || course["name"] == null)
                throw new InvalidDataException("Проверьте даты и название курса.");
            _ = Epoch.AddDays(course["startDay"]!.GetValue<int>());
            if (course["endDay"] != null) _ = Epoch.AddDays(course["endDay"]!.GetValue<int>());
        }
        foreach (var test in root["tests"]?.AsArray() ?? new JsonArray())
        {
            if (test?["timeMillis"] == null || test["score"] == null)
                throw new InvalidDataException("Неполный результат теста.");
            _ = Time(test);
            _ = test["score"]!.GetValue<int>();
        }
        return root;
    }

    internal static void Write(string path, JsonObject root, bool export = false)
    {
        Directory.CreateDirectory(Path.GetDirectoryName(path)!);
        var temp = path + "." + Guid.NewGuid().ToString("N") + ".tmp";
        try
        {
            // Write a snapshot, without cloning the tree or editing the live document.
            using (var stream = new FileStream(temp, FileMode.CreateNew, FileAccess.Write, FileShare.None))
            using (var writer = new Utf8JsonWriter(stream, new JsonWriterOptions { Indented = export }))
            {
                writer.WriteStartObject();
                foreach (var (key, value) in root)
                {
                    if (key == "exportedAt" || export && key == "desktop") continue;
                    writer.WritePropertyName(key);
                    if (value is JsonArray rows)
                    {
                        writer.WriteStartArray();
                        foreach (var row in rows)
                        {
                            if (row == null) writer.WriteNullValue();
                            else row.WriteTo(writer);
                            if (writer.BytesPending >= 65536) writer.Flush();
                        }
                        writer.WriteEndArray();
                    }
                    else if (value == null) writer.WriteNullValue();
                    else value.WriteTo(writer);
                }
                writer.WriteNumber("exportedAt", DateTimeOffset.Now.ToUnixTimeMilliseconds());
                writer.WriteEndObject();
            }
            File.Move(temp, path, true);
        }
        finally { File.Delete(temp); }
    }

    internal static long LastId(JsonArray entries) =>
        entries.Select(x => x?["id"]?.GetValue<long>() ?? 0).DefaultIfEmpty().Max();

    internal static void Update(JsonObject root, int index, DateTime moment, int score,
        int scale, string note, string medicines, long? newId = null)
    {
        var entries = root["attacks"]!.AsArray();
        JsonObject item;
        if (index < 0)
        {
            var id = newId ?? checked(LastId(entries) + 1);
            item = new JsonObject { ["id"] = id, ["mode"] = "STANDARD", ["medications"] = new JsonArray() };
            entries.Add(item);
        }
        else item = entries[index]!.AsObject();
        item["epochDay"] = Day(moment);
        item["timeMillis"] = new DateTimeOffset(moment).ToUnixTimeMilliseconds();
        item["quick"] = false;
        if (score > 0)
        {
            item["intensity"] = score;
            item["scaleMax"] = scale;
        }
        else { item.Remove("intensity"); item.Remove("scaleMax"); }
        if (note.Length > 0) item["note"] = note; else item.Remove("note");
        if (medicines == MedicineNames(item)) return;
        var previous = item["medications"]?.AsArray() ?? new JsonArray();
        var meds = new JsonArray();
        root["medications"] ??= new JsonArray();
        var names = root["medications"]!.AsArray();
        foreach (var name in medicines.Split(';', StringSplitOptions.TrimEntries | StringSplitOptions.RemoveEmptyEntries).Distinct())
        {
            var original = previous.FirstOrDefault(m => m!["name"]!.ToString() == name);
            meds.Add(original?.DeepClone() ?? new JsonObject { ["name"] = name });
            if (!names.Any(n => n?.ToString() == name)) names.Add(name);
        }
        item["medications"] = meds;
        if (meds.Count == 0) item.Remove("relief");
    }

    internal static string MedicineNames(JsonNode item) =>
        string.Join("; ", (item["medications"]?.AsArray() ?? new JsonArray()).Select(m => m!["name"]!.ToString()));
}
