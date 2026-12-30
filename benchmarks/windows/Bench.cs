using System.Diagnostics;
using System.Globalization;
using System.IO;
using System.Text.Json.Nodes;
using System.Windows;
using System.Windows.Controls;

namespace HeadacheDiary;

internal static class Bench
{
    [STAThread]
    public static void Main()
    {
        CultureInfo.CurrentCulture = CultureInfo.GetCultureInfo("ru-RU");
        var app = new Application { ShutdownMode = ShutdownMode.OnExplicitShutdown };
        var dir = Directory.CreateTempSubdirectory("diary-bench-");
        try { MainWindow.Measure(dir.FullName); }
        finally { dir.Delete(true); }
    }

    internal static void Time(string name, Action run, int repeats = 7)
    {
        run();
        var times = new List<double>();
        var memory = new List<long>();
        using var process = Process.GetCurrentProcess();
        var cpu = process.TotalProcessorTime;
        for (int i = 0; i < repeats; i++)
        {
            long start = GC.GetAllocatedBytesForCurrentThread();
            var timer = Stopwatch.StartNew();
            run();
            times.Add(timer.Elapsed.TotalMilliseconds);
            memory.Add(GC.GetAllocatedBytesForCurrentThread() - start);
        }
        var perRun = (process.TotalProcessorTime - cpu).TotalMilliseconds / repeats;
        Console.WriteLine(FormattableString.Invariant(
            $"{name,-20} median {times.Order().ElementAt(repeats/2),8:F2} ms, CPU mean {perRun,8:F2} ms, allocated {memory.Order().ElementAt(repeats/2) / 1024,7} KiB"));
    }
}

internal sealed partial class MainWindow
{
    internal static void Measure(string dir)
    {
        const int rows = 5000;
        var csv = Path.Combine(dir, "synthetic.csv");
        var file = Path.Combine(dir, "synthetic.json");
        var backup = Path.Combine(dir, "export.json");
        var date = DateTime.Today.AddDays(-rows);
        File.WriteAllLines(csv, Enumerable.Range(0,rows)
            .Select(i => $"{date.AddDays(i):yyyy-MM-dd},12:04,да,Пример,4,Тест {i},да")
            .Prepend("Дата,Время,Головная боль,Принятые медикаменты,Интенсивность боли,Комментарии,Тошнота"));
        var data = Diary.Empty();
        Bench.Time("CSV import", () => {
            data = Diary.Empty();
            if (MergeCsv(data, csv) != (rows,0,0)) throw new InvalidDataException();
        }, 3);
        Bench.Time("CSV reimport", () => {
            if (MergeCsv(data, csv) != (0,rows,0)) throw new InvalidDataException();
        });
        Bench.Time("JSON write", () => Diary.Write(file, data));
        Bench.Time("JSON read", () => data = Diary.Read(file));
        Bench.Time("JSON export", () => Diary.Write(backup, data, export:true));
        Bench.Time("JSON transfer", () => Diary.Write(file, Diary.Read(backup)));
        var window = new MainWindow(file) { Width=1280, Height=760, ShowInTaskbar=false, ShowActivated=false,
            WindowStartupLocation=WindowStartupLocation.Manual, Left=-16000, Top=-16000, WindowStyle=WindowStyle.None };
        window.Show();
        void Open(int tab) { window.Navigate(tab); window.UpdateLayout(); }
        Bench.Time("journal + layout", () => { Open(0); Open(1); });
        var field = window.center.Children.OfType<TextBox>().First();
        Bench.Time("3 keys + layout", () => {
            foreach (var query in new[] { "т", "те", "тес" }) { field.Text=query; window.UpdateLayout(); }
        });
        Bench.Time("no hits + layout", () => {
            field.Text = "xyz"; window.UpdateLayout(); field.Text = "xy"; window.UpdateLayout();
        });
        window.Close();
    }
}
