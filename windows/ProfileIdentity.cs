using System.IO;

namespace HeadacheDiary;

/// <summary>The independently distributed Open Source edition never opens the legacy profile automatically.</summary>
internal static class ProfileIdentity
{
    internal const string DirectoryName = "HeadacheDiaryOpenSource";
    internal const string MutexName = @"Local\HeadacheDiaryOpenSourceWindows";
    internal static string DiaryPath(string localApplicationData) =>
        Path.Combine(localApplicationData, DirectoryName, "diary.json");
}
