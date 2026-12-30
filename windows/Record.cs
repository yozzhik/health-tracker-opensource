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
    static readonly Dictionary<string,string[]> Options = new()
    {
        ["locations"] = ["Лоб", "Виски", "Затылок", "Темя", "Вокруг глаз", "Левая сторона", "Правая сторона", "Вся голова", "Шея"],
        ["painTypes"] = ["Пульсирующая", "Давящая", "Сжимающая", "Колющая", "Ноющая", "Жгучая"],
        ["symptoms"] = ["Тошнота", "Рвота", "Светобоязнь", "Звукобоязнь", "Боязнь запахов", "Аура", "Головокружение", "Слабость"],
        ["triggers"] = ["Стресс", "Недосып", "Пересып", "Погода", "Алкоголь", "Пропуск еды", "Кофеин", "Менструация", "Физическая нагрузка", "Экран", "Духота", "Яркий свет", "Шум"],
        ["duration"] = ["Меньше часа", "1–4 часа", "4–12 часов", "12–24 часа", "Больше суток", "Ещё болит"]
    };
    static readonly Dictionary<string,string> Questions = new()
    {
        ["intensity"]="Сила боли", ["medications"]="Лекарства", ["relief"]="Помогло обезболивающее?",
        ["locations"]="Где болит", ["painTypes"]="Характер боли", ["symptoms"]="Симптомы",
        ["triggers"]="Что могло вызвать боль", ["duration"]="Длительность", ["note"]="Заметка"
    };
    static string[] Values(JsonNode? node) => node is JsonArray array
        ? array.Select(n=>n!.ToString()).ToArray() : [];
    static JsonArray Strings(IEnumerable<string> names) => new(names.Select(s=>(JsonNode?)JsonValue.Create(s)).ToArray());
    int WindowHours => data["desktop"]?["hours"]?.GetValue<int>() ?? 8;
    sealed class JournalRow(JsonNode entry)
    {
        internal JsonNode Entry { get; } = entry;
        string? text;
        internal bool Matches(string query)
        {
            if (query.Length == 0) return true;
            if (text == null)
            {
                var time = Diary.Time(Entry);
                text = $"{time:dd.MM.yyyy} {time:d MMMM} {MedicineText(Entry)} {Entry["note"]} {string.Join(" ",Values(Entry["symptoms"]))}";
            }
            return text.Contains(query, StringComparison.CurrentCultureIgnoreCase);
        }
    }

    JournalRow[]? journal;
    JournalRow[] JournalRows => journal ??= All.OrderByDescending(Diary.Time).Select(e => new JournalRow(e)).ToArray();
    JsonNode? Recent
    {
        get
        {
            var latest = JournalRows.FirstOrDefault()?.Entry;
            return latest != null && Diary.Time(latest) > DateTime.Now.AddHours(-WindowHours) ? latest : null;
        }
    }
    long? quickId;
    DateTime undoUntil;
    DateTime? journalMonth;
    bool onlyMeds;
    void Journal()
    {
        var search=Field("");
        Add(center,Label("Поиск по дате, лекарству, заметке или симптомам",14,Muted),5);
        Add(center,search,10);
        var filters=new WrapPanel();Add(center,filters);
        var list=new StackPanel();Add(center,list,0);
        int limit=24;
        JsonNode[]? displayed=null;
        void Refresh(bool typing=false)
        {
            string query=search.Text.Trim();
            // One extra match tells us whether to keep the "show more" button.
            var results=JournalRows
                .Where(row=>journalMonth==null || MonthOf(Diary.Date(row.Entry))==journalMonth)
                .Where(row=>!onlyMeds||HasMedicine(row.Entry))
                .Where(row=>row.Matches(query))
                .Take(limit+1).Select(row=>row.Entry).ToArray();
            if(typing && displayed!=null && displayed.SequenceEqual(results))return;
            displayed=results;
            list.Children.Clear();filters.Children.Clear();
            void Filter(string text,bool active,Action change)
            {
                var b=ActionButton(text,()=>{change();limit=24;Refresh();},active?"#203831":Panel,active?Mint:Muted);
                b.Margin=new Thickness(0,0,6,5);filters.Children.Add(b);
            }
            Filter("Все записи",!onlyMeds && journalMonth==null,()=>{onlyMeds=false;journalMonth=null;});
            Filter("С лекарствами",onlyMeds,()=>onlyMeds=!onlyMeds);
            if(journalMonth!=null)Filter(journalMonth.Value.ToString("MMMM yyyy")+" ×",true,()=>journalMonth=null);
            if(results.Length==0) Add(list,Label(Entries.Count==0?"Пока нет записей.":"По этим условиям записей нет.",15,Muted));
            DateTime? previous=null;
            foreach(var entry in results.Take(limit))
            {
                var period=MonthOf(Diary.Date(entry));
                if(period!=previous)Add(list,Label(CultureInfo.CurrentCulture.TextInfo.ToTitleCase(period.ToString("MMMM yyyy")),17,Ink,true),9);
                previous=period;EntryRow(list,entry,true);
            }
            if(results.Length>limit)Add(list,ActionButton("Показать ещё",()=>{limit+=24;Refresh();}));
        }
        search.TextChanged+=(_,_)=>{limit=24;Refresh(typing:true);};
        Refresh();
    }
    void Record()
    {
        Journal();
        var box=Section(side,"Запись за сегодня");
        var recent=Recent;
        var open=ActionButton("",()=>{
            var latest=Recent;
            selected=latest==null?DateTime.Today:Diary.Date(latest);
            Editor(latest==null?-1:Entries.IndexOf(latest));
        }, "#1E7F55");
        var heading=new StackPanel();
        Add(heading,Label("Болит голова",26,Ink,true),6);
        Add(heading,Label(recent==null?"Заполнить опросник":"Изменить запись · "+Diary.Time(recent).ToString("d MMM HH:mm"),14),0);
        open.Content=heading;open.Padding=new Thickness(16,18,16,18);
        Add(box,open);
        var lastQuick=quickId==null?null:All.FirstOrDefault(e=>e["id"]?.GetValue<long>()==quickId && e["quick"]?.GetValue<bool>()==true);
        if(quickId!=null && lastQuick!=null && DateTime.Now<undoUntil)
            Add(box,ActionButton("Записано   ·   Отменить",()=>{
                if(DateTime.Now<undoUntil)
                {
                    var copy=data.DeepClone().AsObject();
                    copy["attacks"]!.AsArray().RemoveAt(Entries.IndexOf(lastQuick));
                    Commit(copy);
                }
                quickId=null;Draw();
            }));
        else
        {
            var quick=ActionButton("＋   Быстрая запись",()=>Quick(0));
            Add(box,quick);
            var levels=new UniformGrid{Columns=3};
            foreach(var (name,level) in new[]{("Слабая",3),("Умеренная",6),("Сильная",9)})
            {
                var b=ActionButton(name,()=>Quick(level),Tone(level/10d),"#191D17");
                b.Margin=new Thickness(3);
                levels.Children.Add(b);
            }
            Add(box,levels);
        }
        var when=Field(DateTime.Today.ToString("dd.MM.yyyy"));
        Add(box,Label("Запись за другой день",15,Muted),6);
        Add(box,Line(when,ActionButton("Открыть",()=>{
            selected=ParseDate(when.Text); Editor(-1);
        })),0);
    }
    static DateTime ParseDate(string value)
    {
        if(!DateTime.TryParseExact(value.Trim(),"dd.MM.yyyy",CultureInfo.InvariantCulture,DateTimeStyles.None,out var date)
            ||date>DateTime.Today||date.Year<1900)throw new InvalidDataException("Проверьте дату в формате ДД.ММ.ГГГГ. Будущие дни недоступны.");
        return date;
    }
    void Quick(int level)
    {
        if(Recent!=null){MessageBox.Show($"За последние {WindowHours} ч уже есть запись. Её можно изменить кнопкой «Болит голова».");return;}
        var copy=data.DeepClone().AsObject();
        int scale=Scale;
        int score=level==0?0:Math.Clamp((int)Math.Round(level*scale/10d,MidpointRounding.AwayFromZero),1,scale);
        Diary.Update(copy,-1,DateTime.Now,score,scale,"","");
        var entry=copy["attacks"]!.AsArray().Last()!;
        entry["quick"]=true;
        quickId=entry["id"]!.GetValue<long>();
        undoUntil=DateTime.Now.AddSeconds(10);
        Commit(copy);
        var timer=new System.Windows.Threading.DispatcherTimer{Interval=TimeSpan.FromSeconds(10)};
        timer.Tick+=(_,_)=>{timer.Stop();if(page==1 && DateTime.Now>=undoUntil && !editing) Draw();};
        timer.Start();
    }
    int Scale => data["scaleMax"]?.GetValue<int>()==10?10:5;
    bool editing;
    static WrapPanel Choices(IEnumerable<string> options,HashSet<string> chosen,bool single=false,Action? changed=null)
    {
        var panel=new WrapPanel();
        void Paint()
        {
            panel.Children.Clear();
            foreach(var name in options.Distinct())
            {
                bool active=chosen.Contains(name);
                var button=ActionButton(name,()=>{
                    if(single)chosen.Clear();
                    if(active)chosen.Remove(name);else chosen.Add(name);
                    Paint();changed?.Invoke();
                },active?Mint:"#293136",active?"#0B271A":Ink);
                button.Margin=new Thickness(0,0,6,6);button.FontSize=14;
                panel.Children.Add(button);
            }
        }
        Paint();return panel;
    }
    bool Enabled(string key,bool extended)
    {
        var list=data["desktop"]?[extended?"extended":"standard"];
        return list==null ? extended || key is "medications" or "intensity" or "relief" or "note" or "locations" : Values(list).Contains(key);
    }
    internal void Editor(int index)
    {
        views.Remove(page==2 ? 20+tab : page);
        editing=true;LayoutPage();
        header.Children.Clear();
        Add(header,Line(Label(index<0?"Новая запись":"Изменить запись",23,Ink,true),ActionButton("← Назад",Draw)),0);
        center.Children.Clear();side.Children.Clear();
        leftScroll.ScrollToTop();rightScroll.ScrollToTop();
        var item=index<0?null:Entries[index];
        bool extended=item!=null?item["mode"]?.ToString()=="EXTENDED":data["desktop"]?["longMode"]?.GetValue<bool>()==true;
        int scale=item?["scaleMax"]?.GetValue<int>()??Scale;
        int score=item?["intensity"]?.GetValue<int>()??0;
        var main=Section(center);
        var modes=new UniformGrid{Columns=2};
        Add(main,modes);
        var moment=Field((item==null?DateTime.Now:Diary.Time(item)).ToString("HH:mm"));
        moment.Width=90;
        var date=Field(selected.ToString("dd.MM.yyyy"));
        Add(main,Label("Дата и время",13,Muted),4);
        Add(main,Line(date,moment));
        var blocks=new Dictionary<string,StackPanel>();
        StackPanel Question(string key,StackPanel parent)
        {
            var block=new StackPanel();blocks[key]=block;
            Add(parent,block,8);
            Add(block,Label(Questions[key],15,Ink,true),8);
            return block;
        }
        var ratings=new UniformGrid{Columns=Scale==10 && ActualWidth>=1250?10:5};
        void Paint()
        {
            ratings.Children.Clear();
            for(int i=1;i<=scale;i++)
            {
                int n=i;
                var b=ActionButton(n.ToString(),()=>{score=score==n?0:n;Paint();},
                    n==score?Tone(n/(double)scale):"#293136",n==score?"#24120E":Ink);
                b.Margin=new Thickness(2);
                ratings.Children.Add(b);
            }
        }
        Paint();
        Add(Question("intensity",main),ratings);
        var drugs=Question("medications",main);
        var rows=new StackPanel();
        var meds=new List<(TextBox name,TextBox amount)>();
        void Medicine(string name,string amount)
        {
            var a=Field(name);var b=Field(amount);b.Width=87;
            a.ToolTip="Название";b.ToolTip="Количество";
            var less=ActionButton("−",()=>{
                if(ParseTablets(b.Text) is decimal q)b.Text=q<=1?"":$"{q-1:0.###} табл.";
            });
            less.ToolTip="Уменьшить количество";
            var step=ActionButton("+",()=>{
                string text=b.Text.Trim();
                if(text==""){b.Text="1 табл.";return;}
                var parsed=ParseTablets(text);
                if(parsed!=null)b.Text=$"{parsed+1:0.###} табл.";
                else MessageBox.Show("Укажите количество в таблетках, например 1 табл.");
            });
            step.ToolTip="Добавить одну таблетку";
            var row=Line(a,Row(less,b,step));meds.Add((a,b));Add(rows,row,5);
        }
        Add(drugs,Label("Название и количество (например, 2 табл.)",13,Muted),4);
        Add(drugs,rows,4);
        foreach(var med in item?["medications"]?.AsArray()??new JsonArray())
            Medicine(med!["name"]!.ToString(),med["amount"]?.ToString()??"");
        if(meds.Count==0)Medicine("","");
        var fav=new WrapPanel();
        fav.Children.Add(ActionButton("＋ Лекарство",()=>Medicine("","")));
        foreach(var name in Values(data["medications"]).TakeLast(5))
        {
            var b=ActionButton(name,()=>{
                var empty=meds.FindIndex(m=>string.IsNullOrWhiteSpace(m.name.Text));
                if(empty<0)Medicine(name,"");else meds[empty].name.Text=name;
            });
            b.Margin=new Thickness(4,0,0,4);fav.Children.Add(b);
        }
        Add(drugs,fav,0);
        string[] reliefCodes=["YES","LITTLE","NO"];
        string[] reliefNames=["Да","Немного","Нет"];
        int reliefIndex=Array.IndexOf(reliefCodes,item?["relief"]?.ToString());
        var relief=new HashSet<string>();
        if(reliefIndex>=0)relief.Add(reliefNames[reliefIndex]);
        Add(Question("relief",main),Choices(reliefNames,relief,true),0);
        var extra=Section(side);
        var answers=new Dictionary<string,HashSet<string>>();
        foreach(var (key,options) in Options)
        {
            var chosen=new HashSet<string>(Values(item?[key]));
            if(key=="duration" && item?[key]!=null)chosen.Add(item[key]!.ToString());
            answers[key]=chosen;
            var custom=key=="triggers"?Values(data["customTriggers"]):Array.Empty<string>();
            Add(Question(key,extra),Choices(options.Concat(custom).Concat(chosen).ToArray(),chosen,key=="duration"),0);
        }
        var recap=Section(side,"Запись за день");
        var snapshot=Label("",15,Muted);
        Add(recap,snapshot,0);
        var note=Field(item?["note"]?.ToString()??"",75);
        Add(Question("note",extra),note);
        void Mode(bool full)
        {
            extended=full;
            modes.Children.Clear();
            foreach(bool isLong in new[]{false,true})
            {
                bool active=extended==isLong;
                var b=ActionButton(isLong?"Расширенный":"Стандартный",()=>Mode(isLong),active?Mint:"#293136",active?"#0B271A":Ink);
                b.Margin=new Thickness(2);modes.Children.Add(b);
            }
            foreach(var (key,block) in blocks)block.Visibility=Enabled(key,extended)?Visibility.Visible:Visibility.Collapsed;
            bool show=extra.Children.OfType<StackPanel>().Any(x=>x.Visibility==Visibility.Visible);
            ((Border)extra.Parent).Visibility=show?Visibility.Visible:Visibility.Collapsed;
            ((Border)recap.Parent).Visibility=show?Visibility.Collapsed:Visibility.Visible;
            snapshot.Text=$"{selected:d MMMM, dddd} · записей за день: {All.Count(e=>Diary.Date(e)==selected)}";
        }
        Mode(extended);
        var actions=new StackPanel();
        footer.Children.Clear();
        footer.Children.Add(actions);
        var error=Label("",13,"#F39A55");
        var saveButton=ActionButton("Сохранить",()=>{
            if(!TimeOnly.TryParseExact(moment.Text.Trim(),"HH:mm",CultureInfo.InvariantCulture,DateTimeStyles.None,out var clock))
            {error.Text="Проверьте время в формате ЧЧ:ММ.";return;}
            var day=ParseDate(date.Text);
            if(day.Add(clock.ToTimeSpan())>DateTime.Now){error.Text="Выберите время не позже текущего.";return;}
            var copy=data.DeepClone().AsObject();
            var valid=meds.Where(m=>m.name.Text.Trim().Length>0).ToArray();
            if(Enabled("medications",extended) && meds.Any(m=>m.name.Text.Trim()=="" && m.amount.Text.Trim()!="")){error.Text="Укажите название лекарства.";return;}
            bool drugsEnabled=Enabled("medications",extended);
            var names=drugsEnabled?string.Join("; ",valid.Select(m=>m.name.Text.Trim())):item==null?"":Diary.MedicineNames(item);
            Diary.Update(copy,index,day.Add(clock.ToTimeSpan()),Enabled("intensity",extended)?score:item?["intensity"]?.GetValue<int>()??0,
                scale,Enabled("note",extended)?note.Text.Trim():item?["note"]?.ToString()??"",names);
            var record=copy["attacks"]![index<0?Entries.Count:index]!;
            record["mode"]=extended?"EXTENDED":"STANDARD";
            if(drugsEnabled)
            {
                var array=new JsonArray();
                foreach(var (name,amount) in valid)
                {
                    var drug=new JsonObject{["name"]=name.Text.Trim()};
                    if(!string.IsNullOrWhiteSpace(amount.Text))drug["amount"]=amount.Text.Trim();
                    array.Add(drug);
                }
                record["medications"]=array;
            }
            if(Enabled("relief",extended))
            {
                record.AsObject().Remove("relief");
                if(relief.Count>0 && HasMedicine(record))record["relief"]=reliefCodes[Array.IndexOf(reliefNames,relief.First())];
            }
            foreach(var (key,values) in answers)
            {
                if(!Enabled(key,extended))continue;
                if(key!="duration")record[key]=Strings(values);
                else if(values.Count>0)record[key]=values.First();
                else record.AsObject().Remove(key);
            }
            selected=day;month=day.AddDays(1-day.Day);homeTab=0;
            if(page==2)year=day.Year;
            if(page==1 && journalMonth!=null)journalMonth=month;
            Commit(copy);
        },Mint,"#0B271A");
        var line=new UniformGrid{Columns=2};
        line.Children.Add(saveButton);
        var cancel=ActionButton("Отмена",Draw);cancel.Margin=new Thickness(8,0,0,0);
        line.Children.Add(cancel);Add(actions,line,4);
        if(item!=null)Add(actions,ActionButton("Удалить запись",()=>{
            if(MessageBox.Show(this,"Удалить выбранную запись?","Дневник",MessageBoxButton.YesNo,MessageBoxImage.Question,MessageBoxResult.No)!=MessageBoxResult.Yes)return;
            var copy=data.DeepClone().AsObject();copy["attacks"]!.AsArray().RemoveAt(index);Commit(copy);
        },Panel,"#EE5D5D"),0);
        Add(actions,error,0);
    }
}
