using Microsoft.VisualBasic.FileIO;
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
    async Task ImportCsv()
    {
        var picker=new OpenFileDialog{Filter="Migrebot CSV|*.csv"};
        if(picker.ShowDialog(this)!=true)return;
        var source=data;
        var path=picker.FileName;
        var (copy,result)=await Task.Run(()=>{
            var snapshot=source.DeepClone().AsObject();
            return (snapshot,MergeCsv(snapshot,path));
        });
        if(!CanFinishImport(source))return;
        var summary=$"Новых записей — {result.added}. Повторов — {result.duplicates}. Пропущено — {result.skipped}.";
        if(result.added==0){message.Text=summary;return;}
        if(MessageBox.Show(this,summary+" Добавить в дневник?","Migrebot",MessageBoxButton.YesNo)!=MessageBoxResult.Yes)return;
        Commit(copy);message.Text=summary;
    }
    internal static (int added,int duplicates,int skipped) MergeCsv(JsonObject copy,string path)
    {
        using var parser=new TextFieldParser(path,System.Text.Encoding.UTF8,true);
        parser.SetDelimiters(",");
        var header=parser.ReadFields()?.Select(x=>x.Trim().ToLowerInvariant()).ToArray()??[];
        if(!new[]{"дата","головная боль","принятые медикаменты"}.All(header.Contains))
            throw new InvalidDataException("Выберите выгрузку Migrebot с датой, головной болью и медикаментами.");
        var entries=copy["attacks"]!.AsArray();
        var lastId=Diary.LastId(entries);
        var seen=entries.Select(x=>x!["timeMillis"]!.GetValue<long>()/60000).ToHashSet();
        int added=0,duplicates=0,skipped=0;
        while(!parser.EndOfData)
        {
            var fields=parser.ReadFields()??[];
            string Get(string key)=>fields.ElementAtOrDefault(Array.IndexOf(header,key))?.Trim()??"";
            if(Get("головная боль").ToLowerInvariant()=="нет" || !DateTime.TryParseExact(Get("дата"),"yyyy-MM-dd",
                CultureInfo.InvariantCulture,DateTimeStyles.None,out var date)){skipped++;continue;}
            if(!TimeOnly.TryParse(Get("время"),out var clock))clock=new TimeOnly(12,0);
            date=date.Add(clock.ToTimeSpan());
            var minute=new DateTimeOffset(date).ToUnixTimeMilliseconds()/60000;
            if(seen.Contains(minute)||seen.Contains(minute-1)||seen.Contains(minute+1)){duplicates++;continue;}
            seen.Add(minute);
            var drugs=new List<string>();
            var results=new[]{"помогло","немного помогло","не помогло"};
            int effect=3;
            foreach(var line in Get("принятые медикаменты").Split('\n',StringSplitOptions.RemoveEmptyEntries|StringSplitOptions.TrimEntries))
            {
                if(line.ToLowerInvariant()=="нет")continue;
                int comma=line.LastIndexOf(',');
                int index=comma<0?-1:Array.IndexOf(results,line[(comma+1)..].Trim().ToLowerInvariant());
                drugs.Add(index<0?line:line[..comma].Trim());
                if(index>=0)effect=Math.Min(effect,index);
            }
            int.TryParse(Get("интенсивность боли"),out int score);
            var notes=new List<string>();
            if(Get("признаки мигрени").ToLowerInvariant()=="да") notes.Add("Признаки мигрени");
            foreach(var key in new[]{"начало боли","окончание боли"})
                if(Get(key)!="")notes.Add(key+" "+Get(key));
            if(Get("комментарии") is not ("" or "." or "автоматическая запись"))notes.Add(Get("комментарии"));
            Diary.Update(copy,-1,date,Math.Clamp(score,0,10),10,string.Join(". ",notes),string.Join("; ",drugs),checked(++lastId));
            var item=entries.Last()!;
            item["mode"]="EXTENDED";
            item["quick"]=score==0 && Get("принятые медикаменты")=="";
            if(effect<3)item["relief"]=new[]{"YES","LITTLE","NO"}[effect];
            string location=Get("локализация").ToLowerInvariant() switch {"слева"=>"Левая сторона","справа"=>"Правая сторона","вся"=>"Вся голова",_=>Get("локализация")};
            string kind=Get("характер").ToLowerInvariant() switch {"пульсировала"=>"Пульсирующая","давила"=>"Давящая","ныла"=>"Ноющая","колола"=>"Колющая","сжимала"=>"Сжимающая",_=>Get("характер")};
            if(location!="")item["locations"]=new JsonArray(location);
            if(kind!="")item["painTypes"]=new JsonArray(kind);
            var symptoms=new Dictionary<string,string>{{"тошнота","Тошнота"},{"фотофобия","Светобоязнь"},{"фонофобия","Звукобоязнь"},{"аура","Аура"},{"нагрузки","Усиливается при нагрузке"}};
            item["symptoms"]=Strings(symptoms.Where(p=>Get(p.Key).ToLowerInvariant()=="да").Select(p=>p.Value));
            item["triggers"]=Strings(Get("триггеры").Split(',',StringSplitOptions.TrimEntries).Where(t=>t.Length>1 && t.ToLowerInvariant() is not ("нет" or "нету"))
                .Select(t=>t.ToLowerInvariant()=="голод"?"Пропуск еды":char.ToUpper(t[0])+t[1..]));
            added++;
        }
        return (added,duplicates,skipped);
    }
}
