using System.IO;
using System.IO.Compression;
using System.Text.Json.Nodes;
using System.Windows;
using System.Windows.Controls;
using System.Windows.Media;
using System.Windows.Media.Imaging;
using System.Xml.Linq;

namespace HeadacheDiary;

internal static class Verify
{
    internal static void Run(string output)
    {
        Directory.CreateDirectory(output);
        // Pure path/identity regression: never access the actual Windows profile.
        var syntheticProfile = Path.Combine(output, "profile-check");
        if (ProfileIdentity.DiaryPath(syntheticProfile) != Path.Combine(syntheticProfile, "HeadacheDiaryOpenSource", "diary.json") ||
            ProfileIdentity.DiaryPath(syntheticProfile) == Path.Combine(syntheticProfile, "HeadacheDiary", "diary.json") ||
            ProfileIdentity.MutexName == @"Local\HeadacheDiaryWindows")
            throw new InvalidDataException("Open Source profile is not isolated");

        string file = Path.Combine(output, "example.json");
        if (File.Exists(file)) throw new IOException("Выберите пустой каталог для проверки.");
        Task.Run(() => VerifyUpdates.Run(output)).GetAwaiter().GetResult();
        var root = Diary.Empty();
        root["customTriggers"]!.AsArray().Add("Тест");
        root["courses"]!.AsArray().Add(new JsonObject { ["name"] = "Курс", ["startDay"] = 20000 });
        var now = DateTime.Today.AddHours(8);
        // Synthetic legacy record: preserve raw stored result and opaque answers, no scoring.
        root["tests"]!.AsArray().Add(new JsonObject { ["id"]=1, ["type"]="HIT6", ["score"]=42,
            ["timeMillis"]=new DateTimeOffset(now).ToUnixTimeMilliseconds(), ["answers"]=new JsonArray("1","2") });
        for (int i = 0; i < 80; i += 3)
            Diary.Update(root,-1,now.AddDays(-i), (i % 10) + 1,10,i == 0 ? "Утром, после пробуждения" : "",i % 2 == 0 ? "Пример" : "");
        var end = new DateTime(2024, 3, 1);
        var start = end.AddDays(-13);
        if (MainWindow.PreviousStart(start, end, end.AddDays(-27)) != end.AddDays(-27) ||
            MainWindow.PreviousStart(start, end, end.AddDays(-26)) != null ||
            MainWindow.PreviousStart(DateTime.MinValue, end, DateTime.MinValue) != null)
            throw new InvalidDataException("Проверка границ периодов");
        var hours = new[] { 0, 5, 6, 11, 12, 17, 18, 19, 23 }.Select(h => new JsonObject {
            ["timeMillis"] = new DateTimeOffset(end.AddHours(h)).ToUnixTimeMilliseconds()
        });
        if (!MainWindow.TimeBands(hours).SequenceEqual(new[] { 2, 2, 2, 3 }))
            throw new InvalidDataException("Проверка времени приступов");
        var original = root["attacks"]![0]!;
        original["locations"] = new JsonArray("Виски");
        original["medications"]![0]!["amount"]="1 таб.";
        original["mode"]="EXTENDED";
        Diary.Write(file,root);
        var csv=Path.Combine(output,"migraine.csv");
        File.WriteAllText(csv,"Дата,Время,Головная боль,Принятые медикаменты,Интенсивность боли\n2020-03-15,12:04,да,нет,4\n");
        var imported=Diary.Empty();
        if(MainWindow.MergeCsv(imported,csv).added!=1 || MainWindow.MergeCsv(imported,csv).duplicates!=1)
            throw new InvalidDataException("Проверка CSV");
        imported["attacks"]![0]!["id"] = 900L;
        File.AppendAllText(csv, "2020-03-15,12:05,да,нет,4\n2020-03-15,12:06,да,нет,4\n2020-03-15,12:08,да,нет,4\n");
        if (MainWindow.MergeCsv(imported,csv) != (2,2,0) || MainWindow.MergeCsv(imported,csv) != (0,4,0) ||
            imported["attacks"]![1]!["id"]!.GetValue<long>() != 901 || imported["attacks"]![2]!["id"]!.GetValue<long>() != 902)
            throw new InvalidDataException("Повторы или ID при импорте CSV");
        var export = Path.Combine(output,"transfer.json");
        imported["desktop"] = new JsonObject { ["hours"] = 12 };
        imported["unknown"] = new JsonArray("тест", null);
        Diary.Write(export, imported, export:true);
        var transferred = Diary.Read(export);
        if (transferred.ContainsKey("desktop") || !imported.ContainsKey("desktop") ||
            !JsonNode.DeepEquals(imported["attacks"], transferred["attacks"]) ||
            !JsonNode.DeepEquals(imported["unknown"], transferred["unknown"]))
            throw new InvalidDataException("Потеря данных при переносе JSON");
        var app = Application.Current;
        app.ShutdownMode = ShutdownMode.OnExplicitShutdown;
        MainWindow Open(string path, int width)
        {
            var window=new MainWindow(path){Width=width,Height=width==1920?1080:width==870?600:760,ShowInTaskbar=false,ShowActivated=false,
                WindowStartupLocation=WindowStartupLocation.Manual,Left=-16000,Top=-16000,WindowStyle=WindowStyle.None};
            window.Show();
            window.UpdateLayout();
            return window;
        }
        foreach(var width in new[]{870,1080,1280,1366,1920})
        {
            var window=Open(file,width);
            void Shot(string name)
            {
                window.UpdateLayout();
                var bitmap=new RenderTargetBitmap(width,(int)window.Height,96,96,PixelFormats.Pbgra32);
                bitmap.Render(window);
                var png=new PngBitmapEncoder();
                png.Frames.Add(BitmapFrame.Create(bitmap));
                using var stream=File.Create(Path.Combine(output,name+".png"));
                png.Save(stream);
            }
            void Click(string caption)
            {
                window.UpdateLayout();
                var control=Descendants<Button>(window).First(b=>b.IsVisible && b.Content as string==caption);
                control.RaiseEvent(new RoutedEventArgs(Button.ClickEvent));
            }
            Shot(width.ToString());
            if(width==1920)
            {
                Click("Выбранный день");Shot("day");
                Click("Быстрая запись");Shot("quick");
                Click("Сводка месяца");Click("Журнал →");Shot("medlog");
                window.Navigate(3);Shot("preferences");
                window.Navigate(2);Shot("overview");
            }
            if(width==870){window.Navigate(3);Shot("smallsettings");window.Navigate(1);window.Editor(-1);Shot("smalleditor");}
            if(width==1080)
            {
                window.Navigate(1);Shot("record");
                var search=Descendants<TextBox>(window).First(t=>t.IsVisible);
                search.Text="НЕСУЩЕСТВУЮЩАЯ СТРОКА";
                window.UpdateLayout();
                if (!Descendants<TextBlock>(window).Any(t=>t.IsVisible && t.Text=="По этим условиям записей нет."))
                    throw new InvalidDataException("Поиск по журналу");
                search.Text="пРИмер";
                window.UpdateLayout();
                if (!Descendants<TextBlock>(window).Any(t=>t.IsVisible && t.Text.Contains("Пример 1 таб.")))
                    throw new InvalidDataException("Поиск по препарату");
                search.Clear();
                Click("Показать ещё");
                window.Navigate(0);window.Navigate(1);
                window.Editor(0);Shot("edit");
                var fields=Descendants<TextBox>(window).Where(x=>x.IsVisible).ToArray();
                fields.First(x=>x.Text.StartsWith("Утром")).Text="После пробуждения";
                Click("Тошнота"); Click("Сохранить");
                var copy=Diary.Read(file);
                var item=copy["attacks"]![0]!;
                if(item["note"]!.ToString()!="После пробуждения" || item["locations"]![0]!.ToString()!="Виски" ||
                    item["medications"]![0]!["amount"]!.ToString()!="1 таб." || item["symptoms"]![0]!.ToString()!="Тошнота" ||
                    copy["courses"]![0]!["name"]!.ToString()!="Курс" || copy["customTriggers"]![0]!.ToString()!="Тест")
                    throw new InvalidDataException("Потеря данных при сохранении");
                window.Navigate(2);
                foreach(var name in new[]{"Главное","Месяцы","Год","Таблетки","Подробно"}) {Click(name);Shot(name);}
                window.Navigate(3); Shot("settings");
                Click("Отчёты и данные");Shot("files");
                var xlsx=Path.Combine(output,"test.xlsx");
                window.Excel(xlsx);
                using(var archive=ZipFile.OpenRead(xlsx))
                    foreach(var part in archive.Entries){using var stream=part.Open();XDocument.Load(stream);}
                Click("Профилактика");Shot("course");
                Click("Отчёты и данные");Click("Тесты");Shot("test-archive");
                var archived=Diary.Read(file)["tests"]!.AsArray();
                if(archived.Count!=1 || archived[0]!["score"]!.GetValue<int>()!=42 ||
                    archived[0]!["type"]!.ToString()!="HIT6" || archived[0]!["answers"]![1]!.ToString()!="2")
                    throw new InvalidDataException("Потеря архивного результата");
            }
            if(width==1280)
            {
                window.Navigate(2);Click("Год");Shot("year");
                var watch=System.Diagnostics.Stopwatch.StartNew();
                for(int i=0;i<8;i++)
                    foreach(int target in new[]{0,1,3,2}) {window.Navigate(target);window.UpdateLayout();}
                File.WriteAllText(Path.Combine(output,"navigation.txt"),$"{watch.Elapsed.TotalMilliseconds/32:F2} ms");
                window.Navigate(3);Click("Одним цветом");Click("Сохранить настройки");
                if(Diary.Read(file)["desktop"]?["singleColor"]?.GetValue<bool>()!=true)
                    throw new InvalidDataException("Цвет календаря не сохранён");
                window.Navigate(0);Shot("single");
                var days=Descendants<Button>(window).Where(b=>b.IsVisible && b.ToolTip is string tip && tip.Contains("приступов")).ToArray();
                if(days.Length==0 || days.Any(b=>b.Background.ToString()!="#FFEF5E5D"))
                    throw new InvalidDataException("Цвет дней с болью");
                window.Navigate(2);Shot("single-year");
                window.Navigate(3);Click("По силе боли");Click("Сохранить настройки");
                window.Navigate(0);Shot("severity");window.Navigate(3);Click("Одним цветом");Click("Сохранить настройки");
                window.Navigate(1);window.Editor(0);Shot("extended");
            }
            window.Close();
        }
        if(MainWindow.ParseTablets("500 мг")!=null || MainWindow.ParseTablets("1,5 табл.")!=1.5m ||
           MainWindow.ParseTablets("1 таблетка")!=1 || MainWindow.ParseTablets("10 мл")!=null)
            throw new InvalidDataException("Проверка единиц измерения");
        var fastFile=Path.Combine(output,"fast.json");
        var quickWindow=Open(fastFile,1280);
        void Fast(string caption)
        {
            quickWindow.UpdateLayout();
            Descendants<Button>(quickWindow).First(b=>b.IsVisible && b.Content as string==caption && !(b.ToolTip is string tip && tip.Contains(" · ")))
                .RaiseEvent(new RoutedEventArgs(Button.ClickEvent));
        }
        Fast("Быстрая запись");Fast("4");Fast("Виски");Fast("Лоб");Fast("Лоб");Fast("Давящая");Fast("Слабость");Fast("+");Fast("+");
        quickWindow.UpdateLayout();
        Descendants<TextBox>(quickWindow).First(t=>t.IsVisible).Text="Пример";
        Fast("Сохранить приступ");
        var saved=Diary.Read(fastFile)["attacks"]!.AsArray().OfType<JsonNode>().Single();
        if(MainWindow.TabletCount([saved])!=(2m,0) || saved["intensity"]!.GetValue<int>()!=4)
            throw new InvalidDataException("Быстрая запись");
        if(saved["locations"]?.AsArray().Count!=1 || saved["locations"]![0]?.ToString()!="Виски" ||
           saved["painTypes"]![0]?.ToString()!="Давящая" || saved["symptoms"]![0]?.ToString()!="Слабость")
            throw new InvalidDataException("Выбор признаков в быстрой записи");
        Fast("Изменить запись");Fast("−");Fast("Сохранить");
        var edited=Diary.Read(fastFile)["attacks"]!.AsArray().OfType<JsonNode>().Single();
        if(edited["locations"]![0]?.ToString()!="Виски" || edited["symptoms"]![0]?.ToString()!="Слабость")
            throw new InvalidDataException("Потеря признаков при изменении записи");
        if(MainWindow.TabletCount(Diary.Read(fastFile)["attacks"]!.AsArray().OfType<JsonNode>())!=(1m,0))
            throw new InvalidDataException("Изменение количества");
        var baseline=File.ReadAllText(fastFile);
        Fast("‹");Fast("Журнал →");
        bool VisibleLabel(string text)
        {
            quickWindow.UpdateLayout();
            return Descendants<TextBlock>(quickWindow).Any(t=>t.IsVisible && t.Text.Contains(text));
        }
        if(!VisibleLabel("По этим условиям записей нет."))throw new InvalidDataException("Фильтр месяца");
        quickWindow.Navigate(0);Fast("Сегодня");Fast("Журнал →");
        if(!VisibleLabel("Пример 1 табл."))throw new InvalidDataException("Журнал лекарств");
        if(File.ReadAllText(fastFile)!=baseline)throw new InvalidDataException("Данные изменились при навигации");
        quickWindow.Close();
        var fresh=Path.Combine(output,"empty.json");
        var empty=Open(fresh,1080);
        empty.Navigate(1);
        void Press(string caption)
        {
            empty.UpdateLayout();
            Descendants<Button>(empty).First(b=>b.Content as string==caption).RaiseEvent(new RoutedEventArgs(Button.ClickEvent));
        }
        Press("Слабая");Press("Записано   ·   Отменить");
        if(Diary.Read(fresh)["attacks"]!.AsArray().Count!=0)throw new InvalidDataException();
        empty.Editor(-1);Press("3");Press("Сохранить");empty.Close();
        var reopened=Open(fresh,1080);
        if(Diary.Read(fresh)["attacks"]![0]!["intensity"]!.GetValue<int>()!=3)throw new InvalidDataException();
        reopened.Close();
    }

    static IEnumerable<T> Descendants<T>(DependencyObject root)
    {
        for(int i=0;i<VisualTreeHelper.GetChildrenCount(root);i++)
        {
            var child=VisualTreeHelper.GetChild(root,i);
            if(child is T control)yield return control;
            foreach(var descendant in Descendants<T>(child))yield return descendant;
        }
    }
}
