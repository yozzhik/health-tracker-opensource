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
    static long NextId(JsonArray array)=>checked(array.Select(x=>x?["id"]?.GetValue<long>()??0).DefaultIfEmpty().Max()+1);
    void Tests()
    {
        var box=Section(center,"Архив результатов");
        Add(box,Label("Новые специализированные анкеты недоступны. Ранее сохранённые результаты и ответы остаются в дневнике и резервной копии.",15,Ink));
        var history=Section(side,"Сохранённые результаты");
        var tests=data["tests"]?.AsArray()??new JsonArray();
        if(tests.Count==0)Add(history,Label("Архив пока пуст.",14,Muted));
        foreach(var test in tests.OfType<JsonNode>().OrderByDescending(Diary.Time))
            Add(history,Label($"{test["type"]}   ·   исходный результат: {test["score"]}   ·   {Diary.Time(test):d MMM yyyy}",15,Ink,true),4);
    }

    void Courses(JsonNode? course=null)
    {
        var box=Section(center,course==null?"Новый курс":"Изменить курс");
        var name=Field(course?["name"]?.ToString()??"");
        var dose=Field(course?["dose"]?.ToString()??"");
        var start=Field(course==null?DateTime.Today.ToString("dd.MM.yyyy"):Diary.Epoch.AddDays(course["startDay"]!.GetValue<int>()).ToString("dd.MM.yyyy"));
        var end=Field(course?["endDay"]==null?"":Diary.Epoch.AddDays(course["endDay"]!.GetValue<int>()).ToString("dd.MM.yyyy"));
        foreach(var (caption,field) in new[]{("Препарат",name),("Дозировка",dose),("Начало · ДД.ММ.ГГГГ",start),("Окончание · оставьте пустым для текущего курса",end)})
        { Add(box,Label(caption,14,Muted),4);Add(box,field); }
        var courses=data["courses"]?.AsArray()??new JsonArray();
        Add(box,ActionButton("Сохранить курс",()=>{
            var first=ParseDate(start.Text);
            if(name.Text.Trim()=="" || (end.Text!="" && ParseDate(end.Text)<first))throw new InvalidDataException("Проверьте название и даты курса.");
            var copy=data.DeepClone().AsObject();
            copy["courses"]??=new JsonArray();
            var list=copy["courses"]!.AsArray();
            var item=course?.DeepClone().AsObject()??new JsonObject{["id"]=NextId(list)};
            item["name"]=name.Text.Trim();item["dose"]=dose.Text.Trim();item["startDay"]=Diary.Day(first);
            if(end.Text=="")item.Remove("endDay");else item["endDay"]=Diary.Day(ParseDate(end.Text));
            if(course==null)list.Add(item);else list[courses.IndexOf(course)]=item;
            Commit(copy);
        },Mint,"#0B271A"));
        if(course!=null)
        {
            Add(box,ActionButton("Отмена",Draw));
            Add(box,ActionButton("Удалить курс",()=>{
                if(MessageBox.Show(this,"Удалить курс?","Дневник",MessageBoxButton.YesNo)!=MessageBoxResult.Yes)return;
                var copy=data.DeepClone().AsObject();copy["courses"]!.AsArray().RemoveAt(courses.IndexOf(course));Commit(copy);
            },Panel,"#EE5D5D"));
        }
        var history=Section(side,"Курсы · дней с болью за 30 дней");
        if(courses.Count==0)Add(history,Label("После добавления курса здесь появится сравнение до и во время лечения.",14,Muted));
        foreach(var item in courses.OfType<JsonNode>().Reverse())
        {
            var a=Diary.Epoch.AddDays(item["startDay"]!.GetValue<int>());
            var b=item["endDay"]==null?DateTime.Today:Diary.Epoch.AddDays(item["endDay"]!.GetValue<int>());
            var first=All.Select(Diary.Date).DefaultIfEmpty(a).Min();
            string Rate(DateTime lo,DateTime hi)=>lo>hi?"—":(30d*CountDays(All.Where(e=>Diary.Date(e)>=lo && Diary.Date(e)<=hi))/((hi-lo).Days+1)).ToString("0.#");
            var before=Rate(first>a.AddDays(-90)?first:a.AddDays(-90),a.AddDays(-1));
            var button=ActionButton("",()=>{center.Children.Clear();side.Children.Clear();Courses(item);});
            button.Content=Label($"{item["name"]}   {item["dose"]}\n{a:d} — {(item["endDay"]==null?"сейчас":b.ToString("d"))}\nДо · {before}      Во время · {Rate(a,b)}",14);
            button.HorizontalContentAlignment=HorizontalAlignment.Stretch;Add(history,button);
        }
    }
}
