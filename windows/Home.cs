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
    void MonthStrip()
    {
        var grouped=InMonth(month).ToLookup(Diary.Date);
        void Move(DateTime target)
        {
            month=MonthOf(target);selected=target;homeTab=1;Draw();
        }
        var prev=ActionButton("‹",()=>Move(month.AddMonths(-1)));
        prev.IsEnabled=month>new DateTime(1900,1,1);
        var next=ActionButton("›",()=>Move(month.AddMonths(1)));
        next.IsEnabled=month<MonthOf(DateTime.Today);
        if(!next.IsEnabled)next.Opacity=.35;
        var name=CultureInfo.CurrentCulture.TextInfo.ToTitleCase(month.ToString("MMMM yyyy"));
        Add(monthBand,Line(Row(Label(name,24,Ink,true),Label($"   {grouped.Count} дн. с болью",14,Muted)),
            Row(Label("●  Приём лекарства    ",13,Muted),prev,ActionButton("Сегодня",()=>Move(DateTime.Today)),next)),14);
        var strip=new UniformGrid{Rows=1};
        for(int i=0;i<DateTime.DaysInMonth(month.Year,month.Month);i++)
        {
            var date=month.AddDays(i);
            var col=new StackPanel();
            var label=Label(WeekNames[((int)date.DayOfWeek+6)%7],12,date==selected?Ink:Muted);
            label.TextAlignment=TextAlignment.Center;
            Add(col,label,4);
            var b=DayButton(date,grouped[date],42);
            b.Margin=new Thickness(1.5,2,1.5,4);
            b.FontSize=13;
            if(date==selected)b.BorderThickness=new Thickness(2);
            col.Children.Add(b);
            col.Children.Add(new Border{Width=6,Height=6,CornerRadius=new CornerRadius(3),
                Background=grouped[date].Any(HasMedicine)?BrushOf("#BCD5CC"):Brushes.Transparent});
            strip.Children.Add(col);
        }
        Add(monthBand,strip,5);
    }

    void Home()
    {
        Add(center,TabRow(["Выбранный день","Сводка месяца","Быстрая запись"],homeTab,i=>{homeTab=i;Draw();}),18);
        var records=InMonth(month).ToArray();
        if(homeTab==1)
        {
            Add(center,Label("Боль за "+month.ToString("MMMM"),20,Ink,true),16);
            var groups=records.GroupBy(Diary.Date).ToArray();
            var scores=records.Select(Diary.Severity).Where(n=>n>0).ToArray();
            var avg=scores.Length==0?"—":$"{scores.Average()*10:0.#} из 10";
            foreach(var (title,number) in new[]{
                ("Дней с отметкой боли",$"{groups.Length} из {DateTime.DaysInMonth(month.Year,month.Month)}"),
                ("Всего приступов",records.Length.ToString()),
                ("Средняя сила боли",avg),
                ("Дней с сильной болью (от 7 из 10)",groups.Count(g=>g.Any(e=>Diary.Severity(e)>=.7)).ToString()),
                ("Дней с болью без лекарств",groups.Count(g=>!g.Any(HasMedicine)).ToString())})
            {
                Add(center,Line(Label(title,15,Muted),Label(number,16,Ink,true)),12);
                Add(center,new Border{Height=1,Background=BrushOf("#2B3337")},12);
            }
        }
        else if(homeTab==0)
        {
            Add(center,Line(Label(selected.ToString("d MMMM, dddd"),20,Ink,true),
                ActionButton("＋ Добавить",()=>Editor(-1))),14);
            var entries=records.Where(x=>Diary.Date(x)==selected).OrderByDescending(Diary.Time).ToArray();
            if(entries.Length==0) Add(center,Label("За этот день записей нет.",15,Muted));
            foreach(var entry in entries)SelectedEntry(entry);
        }
        else QuickForm();
        MedicationPanel(side,month,records);
    }

    void SelectedEntry(JsonNode entry)
    {
        var facts=new UniformGrid{Columns=4};
        void Fact(string caption,string value)
        {
            var col=new StackPanel{Margin=new Thickness(0,0,9,0)};
            Add(col,Label(caption,13,Muted),5);
            Add(col,Label(value,16,Ink,true),0);
            facts.Children.Add(col);
        }
        var (count,unknown)=TabletCount([entry]);
        Fact("Начало",Diary.Time(entry).ToString("HH:mm"));
        Fact("Длительность",entry["duration"]?.ToString()??"—");
        Fact("Сила боли",entry["intensity"]==null?"Без оценки":$"{entry["intensity"]} из {entry["scaleMax"]}");
        Fact("Таблеток",unknown>0?(count==0?"—":$"≥ {count}"):count.ToString("0.###"));
        Add(center,facts,14);
        if(HasMedicine(entry))Add(center,Label(MedicineText(entry),15,Mint),8);
        var details=new[]{"locations","painTypes","symptoms","triggers"}.SelectMany(k=>Values(entry[k]));
        if(details.Any())Add(center,Label(string.Join(" · ",details),14,Muted),8);
        if(entry["note"]?.ToString() is string note && note.Length>0)Add(center,Label(note),10);
        var change=ActionButton("Изменить запись",()=>Editor(Entries.IndexOf(entry)));
        change.HorizontalAlignment=HorizontalAlignment.Left;
        Add(center,change,14);
        Add(center,new Border{Height=1,Background=BrushOf("#303739")},16);
    }

    internal static decimal? ParseTablets(string? input)
    {
        var value=input?.Trim().ToLowerInvariant()??"";
        var match=System.Text.RegularExpressions.Regex.Match(value,@"^(\d{1,6}(?:[.,]\d{1,3})?)\s*(?:т|таб|табл|таблетка|таблетки|таблеток)\.?$");
        if(match.Success && decimal.TryParse(match.Groups[1].Value.Replace(',','.'),NumberStyles.AllowDecimalPoint,CultureInfo.InvariantCulture,out var number))
            return number;
        return null;
    }
    internal static (decimal total,int unknown) TabletCount(IEnumerable<JsonNode> records)
    {
        decimal total=0;int unknown=0;
        foreach(var entry in records)
        foreach(var m in entry["medications"]?.AsArray()??new JsonArray())
        {
            if(ParseTablets(m?["amount"]?.ToString()) is decimal number)
                total+=number;
            else unknown++;
        }
        return(total,unknown);
    }

    void MedicationPanel(StackPanel host,DateTime period,JsonNode[] records)
    {
        var (total,unknown)=TabletCount(records);
        int days=CountDays(records.Where(HasMedicine));
        int delta=days-threshold;
        var accent=delta>0?"#FF9F92":delta==0?"#FFCF73":Mint;
        var box=new StackPanel();
        var tile=Surface(box,24,22);
        tile.Background=new LinearGradientBrush(ColorOf("#1B493E"),ColorOf("#172D29"),38);
        tile.BorderThickness=new Thickness(0);
        Add(host,tile,14);
        var gear=ActionButton("\uE713",()=>{settingsTab=0;Navigate(3);},"#204038");
        gear.FontFamily=new FontFamily("Segoe MDL2 Assets");gear.ToolTip="Изменить порог приёма";
        var caption=new StackPanel();
        Add(caption,Label(CultureInfo.CurrentCulture.TextInfo.ToTitleCase(period.ToString("MMMM yyyy")),13,"#BCD4CA"),3);
        Add(caption,Label("Таблеток за месяц",18,Ink,true),0);
        Add(box,Line(caption,gear),4);
        Add(box,Label(unknown==0?total.ToString("0.###"):total==0?"—":$"≥ {total:0.###}",60,Ink,true),12);
        if(unknown>0)Add(box,Label($"Без количества в таблетках · {unknown} поз. не учтено",13,"#FFD89B"));
        Add(box,Label($"{days} из {threshold} дней приёма",15,Ink,true),10);
        var progress=new Grid{Height=6,Background=BrushOf("#39544E")};
        var part=Math.Min(1,days/(double)threshold);
        progress.ColumnDefinitions.Add(new ColumnDefinition{Width=new GridLength(part,GridUnitType.Star)});
        progress.ColumnDefinitions.Add(new ColumnDefinition{Width=new GridLength(1-part,GridUnitType.Star)});
        progress.Children.Add(new Border{CornerRadius=new CornerRadius(3),Background=BrushOf(accent)});
        Add(box,progress,12);
        var status=delta>0?$"Порог превышен на {delta} дн.":delta==0?"Порог достигнут":$"До порога { -delta} дн.";
        Add(box,Line(Label(status,14,accent,true),ActionButton("Журнал →",()=>{
            journalMonth=period;onlyMeds=true;Navigate(1);
        },"#203D35")),0);
    }

    void QuickForm()
    {
        int score=0,amount=0;
        var title=Label($"Новая запись · {selected:d MMMM}",18,Ink,true);
        Add(center,title,16);
        Add(center,Label("Сила боли",14,Muted),6);
        var row=new UniformGrid{Columns=Scale};
        void Paint()
        {
            row.Children.Clear();
            for(int i=1;i<=Scale;i++)
            {
                int n=i;
                var b=ActionButton(n.ToString(),()=>{score=n==score?0:n;Paint();},
                    n==score?Mint:"#252D31",n==score?"#123225":Ink);
                b.Padding=new Thickness(0,10,0,10);b.Margin=new Thickness(2);
                row.Children.Add(b);
            }
        }
        Paint();Add(center,row,15);
        var answers=new Dictionary<string,HashSet<string>>();
        var details=Section(side,"Где болит");
        foreach(var key in new[]{"locations","painTypes","symptoms"})
        {
            if(key!="locations")Add(details,Label(Questions[key],15,Ink,true),6);
            var chosen=new HashSet<string>();
            answers[key]=chosen;
            Add(details,Choices(Options[key],chosen),8);
        }
        var drug=Field("");var quantity=Label("0",17,Ink,true);
        quantity.Width=32;quantity.TextAlignment=TextAlignment.Center;
        var error=Label("",13,"#FFBC8D");
        var note=Field("",65);
        void Change(int step){amount=Math.Clamp(amount+step,0,999);quantity.Text=amount.ToString();}
        Add(center,Label("Название лекарства и количество таблеток",14,Muted),6);
        Add(center,Line(drug,Row(ActionButton("−",()=>Change(-1)),quantity,ActionButton("+",()=>Change(1)))),15);
        var recent=Values(data["medications"]).Where(n=>!string.IsNullOrWhiteSpace(n)).Distinct().TakeLast(4);
        var suggestions=new WrapPanel();
        foreach(var name in recent)
        {
            var button=ActionButton(name,()=>drug.Text=drug.Text==name?"":name);
            button.Margin=new Thickness(0,0,6,6);
            suggestions.Children.Add(button);
        }
        if(suggestions.Children.Count>0)Add(center,suggestions,6);
        Add(center,Label("Заметка",14,Muted),5);
        Add(center,note,12);
        Add(center,ActionButton("Сохранить приступ",()=>{
            string name=drug.Text.Trim();
            if((amount>0)!=(name.Length>0) || name.Contains(';'))
            {error.Text="Укажите одно лекарство и количество таблеток.";return;}
            var copy=data.DeepClone().AsObject();
            Diary.Update(copy,-1,selected.Add(DateTime.Now.TimeOfDay),score,Scale,note.Text.Trim(),name);
            var item=copy["attacks"]!.AsArray().Last()!;
            if(amount>0)item["medications"]![0]!["amount"]=$"{amount} табл.";
            foreach(var (key,chosen) in answers)item[key]=Strings(chosen);
            item["quick"]=true;
            homeTab=0;Commit(copy);
        },Mint,"#103426"),6);
        Add(center,error);
    }

    static LinearGradientBrush CalendarGradient() => new(ColorOf("#20795B"),ColorOf("#093E2C"),14);

    Button DayButton(DateTime date,IEnumerable<JsonNode> source,int height)
    {
        int count=source.Count();
        var tone=count==0?"#293034":PainColor(source.Max(Diary.Severity));
        var button=ActionButton(date.Day.ToString(),()=>{
            selected=date; month=date.AddDays(1-date.Day); homeTab=0;page=0; Draw();
        },tone,tone is "#F2D06B" or "#F6A055"?"#25160C":"#FFFFFF");
        button.Margin=new Thickness(height>=48?5:3,3,height>=48?5:3,3);
        button.Padding=new Thickness(0);
        button.Height=height;
        button.FontSize=height>=48?19:15;
        if(date==selected) {button.BorderBrush=Brushes.White;button.BorderThickness=new Thickness(2.5);}
        if(date>DateTime.Today){button.IsEnabled=false;button.Opacity=.35;}
        button.ToolTip=date.ToString("d MMMM")+" · "+(count==0?"нет записей":$"приступов {count}");
        return button;
    }

    void Calendar()
    {
        var box=Section(side);
        ((Border)box.Parent).Background=CalendarGradient();
        var next=ActionButton("›",()=>{month=month.AddMonths(1);selected=month;Draw();});
        next.IsEnabled=month.AddMonths(1)<=DateTime.Today;
        if(!next.IsEnabled)next.Opacity=.4;
        Add(box,Line(Label(CultureInfo.CurrentCulture.TextInfo.ToTitleCase(month.ToString("MMMM yyyy")),17,Ink,true),
            Row(ActionButton("‹",()=>{month=month.AddMonths(-1);selected=month;Draw();}),ActionButton("Сегодня",()=>{selected=DateTime.Today;month=selected.AddDays(1-selected.Day);Draw();}),next)),12);
        var grid=new UniformGrid{Columns=7};
        var headings=new UniformGrid{Columns=7};
        foreach(var day in WeekNames)
        {
            var label=Label(day,13,"#B4D6C9");
            label.TextAlignment=TextAlignment.Center;
            headings.Children.Add(label);
        }
        Add(box,headings,5);
        var records=InMonth(month).ToLookup(Diary.Date);
        for(int i=0;i<(month-Monday(month)).Days;i++)grid.Children.Add(new Border());
        for(int i=0;i<DateTime.DaysInMonth(month.Year,month.Month);i++)grid.Children.Add(DayButton(month.AddDays(i),records[month.AddDays(i)],37));
        Add(box,grid,0);
    }

    void DayDetails()
    {
        var box=Section(side);
        Add(box,Line(Label(selected.ToString("d MMMM, dddd"),17,Ink,true),
            ActionButton("＋ Запись",()=>Editor(-1),Mint,"#0B271A")),8);
        var entries=All.Where(x=>Diary.Date(x)==selected).OrderByDescending(Diary.Time).ToArray();
        if(entries.Length==0) Add(box,Label("В этот день записей нет",14,Muted),0);
        foreach(var entry in entries) EntryRow(box,entry,false);
    }

    static string MedicineText(JsonNode entry)=>string.Join(", ",(entry["medications"]?.AsArray()??new JsonArray())
        .OfType<JsonNode>().Select(m=>$"{m["name"]} {m["amount"]}".Trim()));
    void EntryRow(StackPanel parent,JsonNode entry,bool date)
    {
        var button=ActionButton("",()=>{selected=Diary.Date(entry);Editor(Entries.IndexOf(entry));},Panel);
        var content=new StackPanel();
        string value=entry["intensity"]==null?"Без оценки":$"{entry["intensity"]} из {entry["scaleMax"]}";
        Add(content,Line(Label(Diary.Time(entry).ToString(date?"d MMMM · HH:mm":"HH:mm"),15,Ink,true),Label(value,15,SingleColor?Ink:Tone(Diary.Severity(entry)),true)),4);
        var details=new List<string>{MedicineText(entry),entry["note"]?.ToString()??""};
        foreach(string key in new[]{"locations","painTypes","symptoms","triggers"})
            if(entry[key] is JsonArray values)details.Add(string.Join(", ",values.Select(x=>x?.ToString())));
        if(entry["duration"]!=null)details.Add(entry["duration"]!.ToString());
        string line=string.Join(" · ",details.Where(x=>x.Length>0));
        if(line!="") Add(content,Label(line,14,Muted),0);
        button.Content=content;button.Padding=new Thickness(14,12,14,12);
        button.HorizontalContentAlignment=HorizontalAlignment.Stretch;
        button.ToolTip="Изменить запись";
        Add(parent,button,3);
    }

    void Trend()
    {
        var box=Section(center);
        var days=All.Select(Diary.Date).ToHashSet();
        var first=days.DefaultIfEmpty(DateTime.MaxValue).Min();
        var monday=Monday(DateTime.Today);
        var counts=Enumerable.Range(-15,15).Select(n=>monday.AddDays(n*7)).Where(d=>d>=first)
            .Select(d=>Enumerable.Range(0,7).Count(i=>days.Contains(d.AddDays(i)))).ToList();
        string direction="Пока мало данных";
        if(counts.Count>=8 && counts.TakeLast(8).Any(n=>n>0))
        {
            var avg=counts.TakeLast(4).Average();
            var prev=counts.SkipLast(4).TakeLast(4).Average();
            direction=Math.Abs(avg-prev)<.3 || Math.Abs(avg-prev)<.15*prev?"Без изменений":avg>prev?"Чаще":"Реже";
        }
        Add(box,Line(Label("Тенденция · 12 недель",16,Ink,true),Label(direction,15,Mint,true)),12);
        if(counts.Count==0) {Add(box,Label("Здесь появятся дни с болью за полные недели.",14,Muted),0);return;}
        var graph=new Grid {Height=110};
        var bars=new UniformGrid{Columns=12};
        for(int i=-12;i<0;i++)
        {
            int k=counts.Count+i;
            var col=new StackPanel{VerticalAlignment=VerticalAlignment.Bottom};
            if(k>=0)
            {
                var value=Label(counts[k].ToString(),12,Muted);
                value.TextAlignment=TextAlignment.Center;
                Add(col,value,3);
                Add(col,new Border{Background=BrushOf("#347957"),Height=2+counts[k]*9,CornerRadius=new CornerRadius(5),Width=20},5);
            }
            var date=Label(monday.AddDays(i*7).ToString("dd.MM"),11,Muted);
            date.TextAlignment=TextAlignment.Center;
            Add(col,date,0);
            bars.Children.Add(col);
        }
        graph.Children.Add(bars);
        var curve=new System.Windows.Shapes.Polyline {Stroke=BrushOf(Mint),StrokeThickness=2.5,IsHitTestVisible=false};
        graph.Children.Add(curve);
        graph.SizeChanged+=(_,_)=>{
            curve.Points.Clear();
            for(int i=Math.Max(3,counts.Count-12);i<counts.Count;i++)
                curve.Points.Add(new Point((12-counts.Count+i+.5)*graph.ActualWidth/12,88-counts.Skip(i-3).Take(4).Average()*9));
        };
        Add(box,graph,6);
        if(counts.Count>=4)Add(box,Label($"Среднее за 4 недели · {counts.TakeLast(4).Average():0.#} дн. в неделю",13,Muted),0);
    }
}
