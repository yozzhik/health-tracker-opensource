using System.Diagnostics;
using System.Globalization;
using System.IO;
using System.Text.Json.Nodes;
using System.Windows;
using System.Windows.Controls;
using System.Windows.Controls.Primitives;
using System.Windows.Input;
using System.Windows.Markup;
using System.Windows.Media;
using Microsoft.Win32;

namespace HeadacheDiary;

internal sealed partial class MainWindow
{
    int settingsTab;
    void Settings()
    {
        if(settingsTab==1){Reports();Files();return;}
        if(settingsTab==2){Tests();return;}
        if(settingsTab==3){Courses();return;}
        var options=Section(center,"Календарь и запись");
        var copy=data.DeepClone().AsObject();
        copy["desktop"]??=new JsonObject();
        var prefs=copy["desktop"]!;
        void Select(string caption,string[] labels,int current,Action<int> change)
        {
            Add(options,Label(caption,14,Muted),6);
            var row=new WrapPanel();
            void Refresh(int chosen)
            {
                row.Children.Clear();
                for(int i=0;i<labels.Length;i++)
                {
                    int target=i;
                    var button=ActionButton(labels[i],()=>{change(target);Refresh(target);},i==chosen?Mint:"#293136",i==chosen?"#10251B":Ink);
                    button.Margin=new Thickness(0,0,6,4);row.Children.Add(button);
                }
            }
            Refresh(current);Add(options,row);
        }
        Select("Дни с головной болью в календаре",["По силе боли","Одним цветом"],SingleColor?1:0,i=>prefs["singleColor"]=i==1);
        Select("Режим опроса",["Стандартный","Расширенный"],prefs["longMode"]?.GetValue<bool>()==true?1:0,i=>prefs["longMode"]=i==1);
        Select("Шкала силы боли",["5 баллов","10 баллов"],Scale==5?0:1,i=>copy["scaleMax"]=i==0?5:10);
        Select("Порог приёма за календарный месяц",["10 дней","15 дней"],threshold==10?0:1,i=>prefs["threshold"]=i==0?10:15);
        int[] hours=[1,2,4,8,12,24];
        Select("Считать повторное нажатие изменением записи",hours.Select(n=>n+" ч").ToArray(),Array.IndexOf(hours,WindowHours),i=>prefs["hours"]=hours[i]);
        Select("Спросить об эффекте лекарства",["В опроснике","Через 1 ч","Через 2 ч","Через 3 ч"],
            prefs["delay"]?.GetValue<int>()??0,i=>prefs["delay"]=i);
        var large=Check("Крупный интерфейс",prefs["large"]?.GetValue<bool>()==true);
        Add(options,large);
        Add(options,Label("Напоминание при открытом приложении · ЧЧ:ММ",14,Muted),5);
        var reminder=Field(prefs["reminder"]?.ToString()??"");
        Add(options,Line(reminder,ActionButton("Выключить",()=>reminder.Clear())));
        var backup=Check("Еженедельная копия при запуске",prefs["backup"]?.GetValue<bool>()==true);
        Add(options,backup);
        var controls=Section(side,"Вопросы опросника");
        var flags=new Dictionary<string,List<(string,CheckBox)>>();
        foreach(var mode in new[]{"standard","extended"})
        {
            flags[mode]=new();
            Add(controls,Label(mode=="standard"?"Стандартный":"Расширенный",15,Mint,true),6);
            var choices=new WrapPanel();
            foreach(var (key,name) in Questions)
            {
                var c=Check(name,Enabled(key,mode=="extended"));flags[mode].Add((key,c));
                choices.Children.Add(c);
            }
            Add(controls,choices);
        }
        var triggers=Field(string.Join("; ",Values(data["customTriggers"])));
        var meds=Field(string.Join("; ",Values(data["medications"])));
        Add(controls,Label("Свои факторы через точку с запятой",13,Muted),4);Add(controls,triggers);
        Add(controls,Label("Мои лекарства через точку с запятой",13,Muted),4);Add(controls,meds);
        Add(footer,ActionButton("Сохранить настройки",()=>{
            if(reminder.Text!="" && !TimeOnly.TryParseExact(reminder.Text,"HH:mm",CultureInfo.InvariantCulture,DateTimeStyles.None,out _))
                throw new InvalidDataException("Проверьте время напоминания.");
            prefs["reminder"]=reminder.Text;
            prefs["large"]=large.IsChecked==true;
            prefs["backup"]=backup.IsChecked==true;
            foreach(var (mode,list) in flags)prefs[mode]=Strings(list.Where(pair=>pair.Item2.IsChecked==true).Select(pair=>pair.Item1));
            copy["customTriggers"]=Strings(Names(triggers.Text));
            copy["medications"]=Strings(Names(meds.Text));
            Commit(copy);
            AutoBackup();
            Add(footer,Label("Настройки сохранены",13,Mint),0);
            views.Remove(3);
        },Mint,"#0B271A"),0);
    }
    static string[] Names(string text)=>text.Split(';',StringSplitOptions.RemoveEmptyEntries|StringSplitOptions.TrimEntries).Distinct().ToArray();
    static CheckBox Check(string label,bool value)=>new(){Content=label,IsChecked=value,Foreground=BrushOf(Ink),
        FontSize=14,Margin=new Thickness(0,4,16,6),VerticalContentAlignment=VerticalAlignment.Center};

    void AutoBackup()
    {
        if(data["desktop"]?["backup"]?.GetValue<bool>()!=true)return;
        var folder=Directory.CreateDirectory(Path.Combine(Path.GetDirectoryName(file)!,"Backups"));
        var old=folder.GetFiles("diary-*.json").OrderByDescending(x=>x.LastWriteTimeUtc).ToArray();
        if(old.Length>0 && old[0].LastWriteTimeUtc>DateTime.UtcNow.AddDays(-7))return;
        Diary.Write(Path.Combine(folder.FullName,$"diary-{DateTime.Now:yyyyMMdd-HHmmss}.json"),data);
        foreach(var stale in old.Skip(4))stale.Delete();
    }

    void StartReminders()
    {
        try{AutoBackup();}catch(IOException ex){message.Text=ex.Message;}
        var date=DateTime.Today;
        var sent=DateTime.MinValue;
        var asked=new HashSet<long>();
        var timer=new System.Windows.Threading.DispatcherTimer{Interval=TimeSpan.FromSeconds(30)};
        timer.Tick+=(_,_)=>{
            if(date!=DateTime.Today && !editing)
            {
                date=DateTime.Today;selected=date;month=date.AddDays(1-date.Day);Draw();
            }
            int delay=data["desktop"]?["delay"]?.GetValue<int>()??0;
            if(delay>0 && !editing && IsActive)
            {
                var latest=All.Where(x=>HasMedicine(x) && x["relief"]==null &&
                    Diary.Time(x)>DateTime.Now.AddDays(-1) && Diary.Time(x).AddHours(delay)<=DateTime.Now)
                    .OrderByDescending(Diary.Time).FirstOrDefault();
                if(latest!=null && asked.Add(latest["timeMillis"]!.GetValue<long>()))
                {
                    if(MessageBox.Show(this,"Отметить эффект обезболивающего за "+Diary.Time(latest).ToString("d MMM HH:mm")+"?",
                        "Дневник",MessageBoxButton.YesNo)==MessageBoxResult.Yes)
                    {
                        Navigate(1);selected=Diary.Date(latest);Editor(Entries.IndexOf(latest));return;
                    }
                }
            }
            if(sent!=date && data["desktop"]?["reminder"]?.ToString()==DateTime.Now.ToString("HH:mm") &&
                !All.Any(x=>Diary.Date(x)==date) && !editing)
            {
                sent=date;
                if(MessageBox.Show(this,"Болела ли сегодня голова?","Дневник",MessageBoxButton.YesNo)==MessageBoxResult.Yes)
                {Navigate(1);Editor(-1);}
            }
        };
        timer.Start();
        Closed+=(_,_)=>timer.Stop();
    }
    bool transferring;
    async void Transfer(Func<Task> action)
    {
        if (transferring) return;
        transferring = true;
        try { await action(); }
        catch (Exception ex) { if (IsLoaded) MessageBox.Show(this, ex.Message, "Дневник"); }
        finally { transferring = false; }
    }

    bool CanFinishImport(JsonObject source)
    {
        if (!IsLoaded || page != 3 || settingsTab != 1 || editing) return false;
        if (ReferenceEquals(source, data)) return true;
        message.Text = "Дневник изменился. Повторите импорт.";
        return false;
    }

    void Files()
    {
        var backup=Section(center,"Резервная копия");
        Add(backup,Label("Перенос между Android и Windows через файл JSON. На телефоне откройте «Отчёты и данные» и выберите экспорт дневника.",15,Muted),20);
        Add(backup,ActionButton("Импортировать дневник",()=>Transfer(async ()=>{
            var picker = new OpenFileDialog { Filter = "Дневник JSON|*.json" };
            if (picker.ShowDialog(this) != true) return;
            var source = data;
            var path = picker.FileName;
            var copy = await Task.Run(() => Diary.Read(path));
            if (!CanFinishImport(source)) return;
            copy["desktop"]=data["desktop"]?.DeepClone();
            if (MessageBox.Show(this,$"Заменить дневник на ПК? Записей в файле — {copy["attacks"]!.AsArray().Count}. Предыдущая версия сохранится рядом с дневником.",
                "Импорт",MessageBoxButton.YesNo,MessageBoxImage.Question,MessageBoxResult.No) != MessageBoxResult.Yes) return;
            if (File.Exists(file)) File.Copy(file,file+"."+DateTime.Now.ToString("yyyyMMdd-HHmmssfff")+".bak");
            Commit(copy);
            message.Text = $"Загружено записей — {Entries.Count}";
        })));
        Add(backup,ActionButton("Экспортировать JSON",()=>Transfer(async ()=>{
            var picker = new SaveFileDialog { FileName = $"headache-{DateTime.Today:yyyy-MM-dd}.json", Filter = "Дневник JSON|*.json" };
            if (picker.ShowDialog(this) != true) return;
            var path=picker.FileName;
            if (Path.GetFullPath(path).Equals(Path.GetFullPath(file),StringComparison.OrdinalIgnoreCase))
                throw new IOException("Выберите отдельный файл для копии.");
            var snapshot=data;
            await Task.Run(() => Diary.Write(path,snapshot,export:true));
            message.Text = "Копия сохранена.";
        })));
        Add(backup,ActionButton("Добавить записи Migrebot из CSV",()=>Transfer(ImportCsv)));
        if(message.Parent is Panel oldParent)oldParent.Children.Remove(message);
        Add(backup,message);
        var info=Section(side,"О приложении");
        Add(info,Label("Версия " + typeof(MainWindow).Assembly.GetName().Version!.ToString(3),14,Muted));
        Add(info,Label("Данные хранятся на этом компьютере.",14,Muted));
        Add(info,ActionButton("Открыть папку дневника",()=>{
            Directory.CreateDirectory(Path.GetDirectoryName(file)!);
            Process.Start(new ProcessStartInfo(Path.GetDirectoryName(file)!) { UseShellExecute = true });
        }));
        var status = Label("",13,Mint);
        Add(info,ActionButton("Обновления на GitHub",()=>{
            if (status.Parent == null) Add(info,status,0);
            CheckUpdates(status);
        }));
    }

    bool checkingUpdates;
    async void CheckUpdates(TextBlock status)
    {
        if (checkingUpdates) return;
        checkingUpdates = true;
        using var cancel = new CancellationTokenSource(TimeSpan.FromSeconds(45));
        void Stop(object? sender, EventArgs args) => cancel.Cancel();
        Closed += Stop;
        try
        {
            var version = typeof(MainWindow).Assembly.GetName().Version!;
            var updater = ReleaseUpdater.Public;
            status.Text = "Проверка обновлений…";
            var release = await updater.Check(version, cancel.Token);
            if (!IsLoaded || !status.IsLoaded) return;
            if (release == null) { status.Text = "У вас последняя версия."; return; }
            cancel.CancelAfter(Timeout.InfiniteTimeSpan);
            status.Text = $"Доступна версия {release.Tag}.";
            var picker = new OpenFolderDialog {
                Title = $"Куда скачать и распаковать {release.Tag} в отдельную папку?"
            };
            if (picker.ShowDialog(this) != true) return;
            status.Text = "Загрузка и проверка обновления…";
            cancel.CancelAfter(TimeSpan.FromMinutes(10));
            var parent = picker.FolderName;
            var folder = await Task.Run(() => updater.Stage(release, version, parent, cancel.Token));
            if (!IsLoaded) return;
            status.Text = $"Готово. Закройте дневник и запустите HeadacheDiary.OpenSource.exe из {folder}.";
            try { Process.Start(new ProcessStartInfo(folder) { UseShellExecute = true }); }
            catch (System.ComponentModel.Win32Exception) { /* The full folder path remains visible. */ }
        }
        catch (Exception ex) when (ex is not OutOfMemoryException)
        {
            if (IsLoaded) status.Text = ex is OperationCanceledException
                ? "Время ожидания истекло. Повторите проверку."
                : ex is IOException ? ex.Message
                : "Обновление не завершено. Проверьте соединение и папку загрузки. Текущая версия сохранена.";
        }
        finally
        {
            Closed -= Stop;
            checkingUpdates = false;
        }
    }
}
