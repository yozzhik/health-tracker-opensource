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
    DateTime from=DateTime.Today.AddDays(-29),to=DateTime.Today;
    int year=DateTime.Today.Year;

    void Analytics()
    {
        if(tab==2){YearTable();return;}
        if(tab==1 || tab==3)
        {
            bool meds=tab==3;
            var box=Section(center,meds?"Дни с таблетками по месяцам":"Дни с головной болью по месяцам");
            var rows=Enumerable.Range(-11,12).Select(i=>{
                var date=DateTime.Today.AddMonths(i);
                return (date,count:CountDays(InMonth(date).Where(e=>!meds||HasMedicine(e))));
            }).ToArray();
            foreach(var (date,count) in rows)
                Bar(box,date.ToString("MMM yyyy"),count,31,meds && count>=threshold?"#EE5D5D":Mint);
            if(meds)
            {
                var monthEntries=InMonth(DateTime.Today).Where(HasMedicine).ToArray();
                MedicationPanel(side,DateTime.Today,monthEntries);
                Breakdown(side,"Что принимали",monthEntries.SelectMany(x=>x["medications"]!.AsArray()).Select(m=>m!["name"]!.ToString()));
                Breakdown(side,"Помогло ли",Reliefs(monthEntries));
            }
            else
            {
                var highlights=Section(side,"За 12 месяцев");
                var start=All.Select(Diary.Date).DefaultIfEmpty(DateTime.Today).Min();
                var complete=rows.Where(r=>r.date.AddDays(1-r.date.Day)>=start && r.date.Month!=DateTime.Today.Month).ToArray();
                if(complete.Length==0)Add(highlights,Label("Пока нет полных месяцев наблюдений.",14,Muted));
                else
                {
                    var best=complete.MinBy(r=>r.count);var worst=complete.MaxBy(r=>r.count);
                    Add(highlights,Label($"Меньше всего · {best.date:MMMM yyyy} — {best.count} дн."));
                    Add(highlights,Label($"Больше всего · {worst.date:MMMM yyyy} — {worst.count} дн."));
                }
                Calendar();
            }
            return;
        }
        if(tab==4)Period(center);
        var entries=All.Where(x=>Diary.Date(x)>=from && Diary.Date(x)<=to).ToArray();
        var summary=Section(center);
        Add(summary,Label($"{from:d MMM yyyy} — {to:d MMM yyyy}",15,Muted));
        var scores=entries.Select(Diary.Severity).Where(n=>n>0).ToArray();
        var avg=scores.Length==0?"—":(scores.Average()*10).ToString("0.#");
        string description=$"Дней с болью — {CountDays(entries)}\nПриступов — {entries.Length}\nДней с таблетками — {CountDays(entries.Where(HasMedicine))}\nСредняя сила из 10 — {avg}";
        Add(summary,Label($"{CountDays(entries)} дн. с болью",25,Mint,true));
        Add(summary,Label($"Приступов — {entries.Length}    ·    Дней с таблетками — {CountDays(entries.Where(HasMedicine))}    ·    Сила — {avg} / 10",14));
        Add(summary,ActionButton("Копировать сводку",()=>Clipboard.SetText($"Дневник · {from:d} — {to:d}\n"+description)),0);
        if(tab==0) Trend();
        ComparePeriods(entries);
        Breakdown(center,"Дни с болью по дням недели",entries.Select(Diary.Date).Distinct().Select(d=>WeekNames[((int)d.DayOfWeek+6)%7]));
        var times=Section(side,"Время приступов");
        var bands=TimeBands(entries);
        var names=new[]{"Ночь · 00–06","Утро · 06–12","День · 12–18","Вечер · 18–24"};
        for(var i=0;i<4;i++) Bar(times,names[i],bands[i],Math.Max(1,bands.Max()),Mint);
        Add(times,Label("Число записей по местному времени",13,Muted),0);
        Breakdown(side,"По силе боли",entries.Select(e=>Diary.Severity(e) switch {<=0=>"Без оценки",<=.4=>"Слабая",<=.7=>"Умеренная",_=>"Сильная"}));
        Breakdown(side,"Что могло вызвать боль",entries.SelectMany(e=>Values(e["triggers"])));
        if(tab==0)
        {
            var days=entries.Select(Diary.Date).Distinct().Order().ToArray();
            int gap=days.Zip(days.Skip(1),(a,b)=>(b-a).Days-1).DefaultIfEmpty(0).Max();
            var info=Section(side,"Между приступами");
            Add(info,Label(days.Length<2?"Для сравнения нужны два дня с записями.":$"Самый длинный перерыв — {gap} дн.",15,Muted),0);
            return;
        }
        foreach(var key in new[]{"locations","painTypes","symptoms"})
            Breakdown(key=="locations"?center:side,Questions[key],entries.SelectMany(e=>Values(e[key])));
        Breakdown(center,"Длительность",entries.Select(e=>e["duration"]?.ToString()??"").Where(s=>s!=""));
        Breakdown(side,"Эффект обезболивающего",Reliefs(entries));
        Breakdown(center,"Лекарства",entries.SelectMany(e=>e["medications"]?.AsArray()??new JsonArray()).Select(m=>m!["name"]!.ToString()));
    }

    internal static int[] TimeBands(IEnumerable<JsonNode> entries)
    {
        var bands = new int[4];
        foreach (var entry in entries) bands[Diary.Time(entry).Hour / 6]++;
        return bands;
    }

    internal static DateTime? PreviousStart(DateTime start, DateTime end, DateTime first)
    {
        int length = (end - start).Days + 1;
        return length > 0 && (start - first).Days >= length ? start.AddDays(-length) : null;
    }

    void ComparePeriods(JsonNode[] entries)
    {
        var box = Section(center, "Изменения за период");
        var previous = PreviousStart(from, to, All.Select(Diary.Date).DefaultIfEmpty(from).Min());
        var earlier = previous.HasValue
            ? All.Where(e => Diary.Date(e) >= previous.Value && Diary.Date(e) < from).ToArray()
            : Array.Empty<JsonNode>();
        if (previous == null || entries.Length + earlier.Length == 0)
        {
            Add(box, Label("Для сравнения не хватает записей за два периода.", 14, Muted), 0);
            return;
        }
        Add(box, Label($"Ранее   {previous:dd.MM.yy} – {from.AddDays(-1):dd.MM.yy}     →     {from:dd.MM.yy} – {to:dd.MM.yy}", 14, Muted));
        void Row(string caption, int before, int current)
        {
            var change = (current - before).ToString("+0;-0;0");
            Add(box, Line(Label(caption, 15), Label($"{before}    →    {current}       ({change})", 15, Mint, true)), 6);
        }
        Row("Дней с болью", CountDays(earlier), CountDays(entries));
        Row("Приступов", earlier.Length, entries.Length);
        Row("Дней с таблетками", CountDays(earlier.Where(HasMedicine)), CountDays(entries.Where(HasMedicine)));
    }

    static IEnumerable<string> Reliefs(IEnumerable<JsonNode> entries) =>
        entries.Where(e=>e["relief"]!=null).Select(e=>e["relief"]!.ToString() switch {"YES"=>"Помогло","LITTLE"=>"Немного",_=>"Не помогло"});

    void Period(StackPanel parent)
    {
        var box=Section(parent,"Период");
        var presets=new WrapPanel();
        foreach(var (caption,days) in new[]{("14 дней",14),("30 дней",30),("3 месяца",90),("Год",365),("Всё время",0)})
        {
            var b=ActionButton(caption,()=>{
                to=DateTime.Today;
                from=days switch {0=>All.Select(Diary.Date).DefaultIfEmpty(to).Min(),90=>to.AddMonths(-3).AddDays(1),365=>to.AddYears(-1).AddDays(1),_=>to.AddDays(1-days)};
                Draw();
            });
            b.Margin=new Thickness(0,0,5,4);presets.Children.Add(b);
        }
        Add(box,presets,6);
        var first=Field(from.ToString("dd.MM.yyyy"));var end=Field(to.ToString("dd.MM.yyyy"));
        var dates=new UniformGrid{Columns=2};dates.Children.Add(first);dates.Children.Add(end);
        Add(box,Line(dates,ActionButton("Применить",()=>{
            var start=ParseDate(first.Text);var finish=ParseDate(end.Text);
            if(start>finish)throw new InvalidDataException("Проверьте порядок дат.");
            from=start;to=finish;Draw();
        })),0);
    }

    static void Breakdown(StackPanel parent,string title,IEnumerable<string> values)
    {
        var box=Section(parent,title);
        var groups=values.GroupBy(x=>x).OrderByDescending(g=>g.Count()).ToArray();
        if(groups.Length==0) Add(box,Label("Нет отметок за период",14,Muted),0);
        foreach(var group in groups)Bar(box,group.Key,group.Count(),groups[0].Count(),Mint);
    }

    static void Bar(StackPanel box,string name,int count,int maximum,string color)
    {
        var track=new Grid{Height=8,Background=BrushOf("#253D31")};
        track.ColumnDefinitions.Add(new ColumnDefinition{Width=new GridLength(count,GridUnitType.Star)});
        track.ColumnDefinitions.Add(new ColumnDefinition{Width=new GridLength(maximum-count,GridUnitType.Star)});
        track.Children.Add(new Border{Background=BrushOf(color),CornerRadius=new CornerRadius(4)});
        var label=Label(name,14);label.Width=144;
        var total=Label(count.ToString(),14,Ink,true);total.Width=35;total.TextAlignment=TextAlignment.Right;
        var line=Line(track,total);DockPanel.SetDock(label,Dock.Left);line.Children.Insert(0,label);
        Add(box,line,10);
    }

    static readonly ControlTemplate HeatTemplate=(ControlTemplate)XamlReader.Parse("""
        <ControlTemplate xmlns="http://schemas.microsoft.com/winfx/2006/xaml/presentation" TargetType="Button">
          <Border Name="Day" CornerRadius="4" Background="{TemplateBinding Background}" BorderBrush="{TemplateBinding BorderBrush}" BorderThickness="1"/>
          <ControlTemplate.Triggers>
            <Trigger Property="IsMouseOver" Value="True"><Setter TargetName="Day" Property="BorderBrush" Value="White"/></Trigger>
            <Trigger Property="IsKeyboardFocused" Value="True"><Setter TargetName="Day" Property="BorderBrush" Value="#70E1A1"/></Trigger>
          </ControlTemplate.Triggers>
        </ControlTemplate>
        """);
    void YearTable()
    {
        var box=Section(center);
        var next=ActionButton("›",()=>{year++;selected=new DateTime(year,1,1);Draw();});
        next.IsEnabled=year<DateTime.Today.Year;
        Add(box,Line(Label($"Январь — декабрь {year}",17,Ink,true),Row(ActionButton("‹",()=>{year--;selected=new DateTime(year,1,1);Draw();}),next)),14);
        var table=new Grid();
        table.ColumnDefinitions.Add(new ColumnDefinition{Width=new GridLength(46)});
        for(int i=0;i<31;i++)table.ColumnDefinitions.Add(new ColumnDefinition());
        table.ColumnDefinitions.Add(new ColumnDefinition{Width=new GridLength(36)});
        void Cell(FrameworkElement element,int row,int col,int span=1)
        {
            Grid.SetRow(element,row);Grid.SetColumn(element,col);Grid.SetColumnSpan(element,span);
            table.Children.Add(element);
        }
        table.RowDefinitions.Add(new RowDefinition{Height=new GridLength(25)});
        foreach(int i in new[]{1,5,10,15,20,25,30})
        {
            var label=Label(i.ToString(),12,Muted);
            label.TextAlignment=TextAlignment.Center;
            Cell(label,0,i==1?1:i-1,i==1?1:3);
        }
        Cell(Label("  дн.",12,Muted),0,32);
        var dates=All.ToLookup(Diary.Date);
        for(int m=1;m<=12;m++)
        {
            table.RowDefinitions.Add(new RowDefinition{Height=new GridLength(28)});
            Cell(Label(new DateTime(year,m,1).ToString("MMM").TrimEnd('.'),14,Muted),m,0);
            int total=0;
            for(int d=1;d<=DateTime.DaysInMonth(year,m);d++)
            {
                var date=new DateTime(year,m,d);
                var records=dates[date];
                if(records.Any())total++;
                var color=records.Any()?PainColor(records.Max(Diary.Severity)):"#20342A";
                var b=ActionButton("",()=>{selected=date;Draw();},color);
                b.Padding=new Thickness(0);b.Template=HeatTemplate;b.Margin=new Thickness(0,2,1,2);
                b.IsEnabled=date<=DateTime.Today;if(!b.IsEnabled)b.Opacity=.32;
                b.ToolTip=$"{date:d MMMM} · записей {records.Count()}";
                if(date==selected)b.BorderBrush=Brushes.White;
                Cell(b,m,d);
            }
            var value=Label(total.ToString(),15,total>=15?"#EE5D5D":total>=8?"#F39A55":total>=4?"#F2D06B":Mint,true);
            value.TextAlignment=TextAlignment.Right;Cell(value,m,32);
        }
        Add(box,table,12);
        var legend=new WrapPanel();
        if(SingleColor)legend.Children.Add(Label("● День с головной болью",13,Coral,true));
        else foreach(var (name,color) in new[]{("Слабая",Tone(.3)),("Умеренная",Tone(.6)),("Сильная",Coral),("Без оценки",Tone(0))})
            legend.Children.Add(Label("● "+name+"    ",13,color,true));
        Add(box,legend,0);
        DayDetails();
        Breakdown(side,"По месяцам",All.Where(e=>Diary.Date(e).Year==year).Select(Diary.Date).Distinct().Select(d=>d.ToString("MMMM")));
    }
}
