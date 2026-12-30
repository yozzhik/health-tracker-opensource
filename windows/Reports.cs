using System.IO.Compression;
using System.Windows.Documents;
using System.Xml.Linq;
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
    void Reports()
    {
        Period(center);
        var box=Section(center,"Отчёт для врача");
        Add(box,ActionButton("Печать или сохранение в PDF",()=>{
            var printer=new PrintDialog();
            if(printer.ShowDialog()!=true)return;
            var doc=new FlowDocument { PageWidth=printer.PrintableAreaWidth,PageHeight=printer.PrintableAreaHeight,
                PagePadding=new Thickness(44),ColumnWidth=printer.PrintableAreaWidth,FontSize=14,FontFamily=new FontFamily("Segoe UI") };
            void LineText(string text,double size=14)=>doc.Blocks.Add(new Paragraph(new Run(text)){FontSize=size});
            LineText($"Дневник головной боли · {from:d} — {to:d}",21);
            var records=All.Where(e=>Diary.Date(e)>=from && Diary.Date(e)<=to).ToArray();
            LineText($"Приступов — {records.Length}. Дней с болью — {CountDays(records)}. Дней с обезболивающим — {CountDays(records.Where(HasMedicine))}.");
            foreach(var row in Rows().Skip(1))LineText(string.Join(" · ",row.Where(s=>s!="")));
            foreach(var test in data["tests"]?.AsArray().OfType<JsonNode>()??[])
                if(Diary.Time(test).Date>=from && Diary.Time(test).Date<=to)LineText($"{test["type"]} · {Diary.Time(test):d} · {test["score"]} балл.");
            foreach(var c in data["courses"]?.AsArray().OfType<JsonNode>()??[])
                if(c["startDay"]!.GetValue<int>()<=Diary.Day(to) && (c["endDay"]?.GetValue<int>()??int.MaxValue)>=Diary.Day(from))
                    LineText($"Курс · {c["name"]} {c["dose"]} с {Diary.Epoch.AddDays(c["startDay"]!.GetValue<int>()):d}");
            printer.PrintDocument(((IDocumentPaginatorSource)doc).DocumentPaginator,"Дневник головной боли");
        }));
        Add(box,ActionButton("Выгрузить Excel",()=>{
            var picker=new SaveFileDialog{FileName=$"Дневник-{from:yyyy-MM-dd}-{to:yyyy-MM-dd}.xlsx",Filter="Excel|*.xlsx"};
            if(picker.ShowDialog(this)!=true)return;
            Excel(picker.FileName);
            message.Text="Файл Excel сохранён.";
        }),0);
    }
    IEnumerable<string[]> Rows()
    {
        yield return ["Дата","Время","Сила","Лекарства","Помогло","Где болит","Характер","Симптомы","Факторы","Длительность","Заметка"];
        foreach(var e in All.Where(x=>Diary.Date(x)>=from && Diary.Date(x)<=to).OrderBy(Diary.Time))
        {
            string Join(string key)=>string.Join(", ",Values(e[key]));
            var meds=string.Join("; ",(e["medications"]?.AsArray()??new JsonArray()).Select(m=>$"{m!["name"]} {m["amount"]}".Trim()));
            yield return [Diary.Date(e).ToString("d"),Diary.Time(e).ToString("HH:mm"),
                e["intensity"]==null?"Без оценки":$"{e["intensity"]}/{e["scaleMax"]}",meds,Reliefs([e]).FirstOrDefault()??"",
                Join("locations"),Join("painTypes"),Join("symptoms"),Join("triggers"),e["duration"]?.ToString()??"",e["note"]?.ToString()??""];
        }
    }
    internal void Excel(string path)
    {
        XNamespace sheet="http://schemas.openxmlformats.org/spreadsheetml/2006/main";
        XNamespace rel="http://schemas.openxmlformats.org/package/2006/relationships";
        XNamespace types="http://schemas.openxmlformats.org/package/2006/content-types";
        XNamespace office="http://schemas.openxmlformats.org/officeDocument/2006/relationships";
        using var buffer=new MemoryStream();
        using(var zip=new ZipArchive(buffer,ZipArchiveMode.Create,true))
        {
            void Part(string name,XElement element)
            {
                using var stream=zip.CreateEntry(name).Open();
                element.Save(stream,SaveOptions.DisableFormatting);
            }
            XElement Link(string type,string target)=>new(rel+"Relationships",new XElement(rel+"Relationship",
                new XAttribute("Id","rId1"),new XAttribute("Type",office.NamespaceName+"/"+type),new XAttribute("Target",target)));
            XElement Type(string path,string type)=>new(types+"Override",new XAttribute("PartName",path),
                new XAttribute("ContentType","application/vnd.openxmlformats-officedocument.spreadsheetml."+type+"+xml"));
            Part("[Content_Types].xml",new XElement(types+"Types",new XElement(types+"Default",new XAttribute("Extension","rels"),
                new XAttribute("ContentType","application/vnd.openxmlformats-package.relationships+xml")),
                Type("/xl/workbook.xml","sheet.main"),Type("/xl/worksheets/sheet1.xml","worksheet")));
            Part("_rels/.rels",Link("officeDocument","xl/workbook.xml"));
            Part("xl/_rels/workbook.xml.rels",Link("worksheet","worksheets/sheet1.xml"));
            Part("xl/workbook.xml",new XElement(sheet+"workbook",new XElement(sheet+"sheets",new XElement(sheet+"sheet",
                new XAttribute("name","Дневник"),new XAttribute("sheetId","1"),new XAttribute(office+"id","rId1")))));
            var rows=Rows().Select(row=>new XElement(sheet+"row",row.Select(value=>new XElement(sheet+"c",
                new XAttribute("t","inlineStr"),new XElement(sheet+"is",new XElement(sheet+"t",value))))));
            Part("xl/worksheets/sheet1.xml",new XElement(sheet+"worksheet",
                new XElement(sheet+"cols",new XElement(sheet+"col",new XAttribute("min",1),new XAttribute("max",11),
                new XAttribute("width",24),new XAttribute("customWidth",1))),new XElement(sheet+"sheetData",rows)));
        }
        File.WriteAllBytes(path,buffer.ToArray());
    }
}
