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

internal sealed partial class MainWindow : Window
{
    const string Ink = "#EFF4F3", Muted = "#A5B1B4", Mint = "#95E0BF", Panel = "#1B2125";
    readonly string file;
    JsonObject data;
    JsonArray Entries => data["attacks"]!.AsArray();
    DateTime selected = DateTime.Today;
    int page;
    readonly Grid layout = new();
    readonly Grid footerHost = new(), leftHost=new(), rightHost=new();
    StackPanel footer = new(), center = new(), side = new();
    sealed record View(object State, StackPanel Left, StackPanel Right, StackPanel Footer);
    readonly Dictionary<int,View> views = new();
    void SwitchPanel(Grid host, ref StackPanel current, StackPanel? next)
    {
        if(current==next)return;
        var previous=current;
        if(views.Values.Any(v=>v.Left==previous || v.Right==previous || v.Footer==previous))
            current.Visibility=Visibility.Collapsed;
        else host.Children.Remove(current);
        current=next??new();
        if(current.Parent==null)host.Children.Add(current);
        current.Visibility=Visibility.Visible;
    }

    void Forget(int key)
    {
        if(!views.Remove(key,out var old))return;
        leftHost.Children.Remove(old.Left);
        rightHost.Children.Remove(old.Right);
        footerHost.Children.Remove(old.Footer);
    }
    bool SingleColor => data["desktop"]?["singleColor"]?.GetValue<bool>() != false;
    const string Coral="#EF5E5D";
    string PainColor(double severity) => SingleColor ? Coral : Tone(severity);
    ILookup<DateTime,JsonNode>? byMonth;
    static DateTime MonthOf(DateTime day) => day.AddDays(1-day.Day);
    readonly StackPanel menu = new() { Orientation = Orientation.Horizontal };
    readonly StackPanel header = new();
    readonly StackPanel monthBand=new();
    (DateTime today,DateTime month,DateTime selected)? bandState;
    readonly ScrollViewer leftScroll = new(), rightScroll = new();
    readonly TextBlock message = Label("",13,Mint);
    readonly string[] pages = ["Календарь","Записи","Аналитика","Настройки"];
    readonly string[] icons = ["\uE787","\uE8FD","\uE9D2","\uE713"];
    static readonly FontFamily BodyFont = new(new Uri("pack://application:,,,/"), "./Fonts/#Manrope");
    int homeTab=1, tab;
    readonly Button newEntry;
    readonly Grid topBar=new();
    readonly List<Button> navigation=new();
    int threshold => data["desktop"]?["threshold"]?.GetValue<int>() ?? 10;
    DateTime month = DateTime.Today.AddDays(1-DateTime.Today.Day);
    static readonly string[] WeekNames = ["Пн","Вт","Ср","Чт","Пт","Сб","Вс"];
    IEnumerable<JsonNode> All => Entries.OfType<JsonNode>();
    static DateTime Monday(DateTime date) => date.AddDays(-(((int)date.DayOfWeek+6)%7));
    static int CountDays(IEnumerable<JsonNode> records) => records.Select(Diary.Date).Distinct().Count();
    static bool HasMedicine(JsonNode record) => record["medications"]?.AsArray().Count > 0;
    internal void Navigate(int target)
    {
        if(editing && MessageBox.Show(this,"Закрыть опросник без сохранения?","Дневник",MessageBoxButton.YesNo,MessageBoxImage.Question,MessageBoxResult.No)!=MessageBoxResult.Yes)return;
        page = target;
        if(page==0 && MonthOf(selected)!=month)month=MonthOf(selected);
        Draw();
    }
    [STAThread]
    public static void Main(string[] args)
    {
        CultureInfo.CurrentCulture = CultureInfo.GetCultureInfo("ru-RU");
        var app = new Application();
        if (args is ["--verify", var output]) { Verify.Run(output); return; }
        using var mutex = new Mutex(true, @"Local\HeadacheDiaryWindows", out var owner);
        if (!owner) { MessageBox.Show("Дневник уже открыт."); return; }
        var path = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData),
            "HeadacheDiary", "diary.json");
        try { app.Run(new MainWindow(path)); }
        catch (Exception ex) { MessageBox.Show(ex.Message, "Дневник головной боли"); }
    }

    internal MainWindow(string path)
    {
        file = path;
        data = File.Exists(file) ? Diary.Read(file) : Diary.Empty();
        Title = "Дневник головной боли";
        Width = Math.Min(1440, SystemParameters.WorkArea.Width);
        Height = Math.Min(900, SystemParameters.WorkArea.Height);
        MinWidth = 870; MinHeight = 600;
        WindowStartupLocation = WindowStartupLocation.CenterScreen;
        FontFamily = BodyFont;
        FontSize = 15;
        Background = BrushOf("#0B0F0D");
        Foreground = BrushOf(Ink);
        Resources[typeof(Button)] = XamlReader.Parse("""
            <Style xmlns="http://schemas.microsoft.com/winfx/2006/xaml/presentation" TargetType="Button">
              <Setter Property="Template">
                <Setter.Value><ControlTemplate TargetType="Button">
                  <Border Name="Surface" CornerRadius="10" Background="{TemplateBinding Background}"
                    Padding="{TemplateBinding Padding}" BorderThickness="{TemplateBinding BorderThickness}" BorderBrush="{TemplateBinding BorderBrush}">
                    <ContentPresenter VerticalAlignment="Center" HorizontalAlignment="{TemplateBinding HorizontalContentAlignment}"/>
                  </Border>
                  <ControlTemplate.Triggers>
                    <Trigger Property="IsMouseOver" Value="True"><Setter TargetName="Surface" Property="BorderBrush" Value="#95E0BF"/></Trigger>
                    <Trigger Property="IsKeyboardFocused" Value="True"><Setter TargetName="Surface" Property="BorderBrush" Value="White"/></Trigger>
                    <Trigger Property="IsPressed" Value="True"><Setter TargetName="Surface" Property="Opacity" Value="0.7"/></Trigger>
                  </ControlTemplate.Triggers>
                </ControlTemplate></Setter.Value>
              </Setter>
            </Style>
            """);
        Resources[typeof(ScrollBar)] = XamlReader.Parse("""
            <Style xmlns="http://schemas.microsoft.com/winfx/2006/xaml/presentation" TargetType="ScrollBar">
              <Setter Property="Width" Value="9"/>
              <Setter Property="Template">
                <Setter.Value><ControlTemplate TargetType="ScrollBar">
                  <Track Name="PART_Track" IsDirectionReversed="True" Orientation="Vertical">
                    <Track.Thumb><Thumb><Thumb.Template><ControlTemplate TargetType="Thumb">
                      <Border Background="#456553" Margin="3,0,0,0" CornerRadius="3"/>
                    </ControlTemplate></Thumb.Template></Thumb></Track.Thumb>
                  </Track>
                </ControlTemplate></Setter.Value>
              </Setter>
            </Style>
            """);
        Background=BrushOf("#121618");
        UseLayoutRounding=true;
        TextOptions.SetTextFormattingMode(this,TextFormattingMode.Display);
        Content = layout;
        layout.MaxWidth=1660;
        layout.Margin=new Thickness(28,0,28,16);
        layout.ColumnDefinitions.Add(new ColumnDefinition());
        layout.ColumnDefinitions.Add(new ColumnDefinition());
        layout.RowDefinitions.Add(new RowDefinition { Height=new GridLength(72) });
        layout.RowDefinitions.Add(new RowDefinition { Height=GridLength.Auto });
        layout.RowDefinitions.Add(new RowDefinition());
        var brand=Row(Label("\uE9D9",21,Mint),Label("Дневник",19,Ink,true));
        ((TextBlock)brand.Children[0]).FontFamily=new FontFamily("Segoe MDL2 Assets");
        brand.HorizontalAlignment=HorizontalAlignment.Left;
        topBar.Children.Add(brand);
        menu.HorizontalAlignment=HorizontalAlignment.Center;
        menu.VerticalAlignment=VerticalAlignment.Center;
        topBar.Children.Add(menu);
        for(int i=0;i<pages.Length;i++)
        {
            int target=i;
            var button=ActionButton("",()=>Navigate(target));
            var icon=Label(icons[i],16);icon.FontFamily=new FontFamily("Segoe MDL2 Assets");
            button.Content=Row(icon,Label(pages[i],14,Ink,true));
            button.Padding=new Thickness(9,10,12,10);
            menu.Children.Add(button);navigation.Add(button);
        }
        newEntry=ActionButton("＋ Новая запись",()=>{
            if(editing)return;
            if(page!=0)selected=DateTime.Today;
            Editor(-1);
        },Mint,"#0E3022");
        newEntry.HorizontalAlignment=HorizontalAlignment.Right;
        newEntry.VerticalAlignment=VerticalAlignment.Center;
        topBar.Children.Add(newEntry);
        var nav=new Border{Child=topBar,BorderThickness=new Thickness(0,0,0,1),BorderBrush=BrushOf("#303739")};
        Grid.SetColumnSpan(Place(nav,0,0),2);
        Grid.SetColumnSpan(Place(header,0,1),2);
        header.Margin=new Thickness(0,18,0,18);
        foreach (var (scroller,content,column) in new[]{ (leftScroll,leftHost,0),(rightScroll,rightHost,1) })
        {
            scroller.Content = content;
            scroller.VerticalScrollBarVisibility = ScrollBarVisibility.Auto;
            scroller.HorizontalScrollBarVisibility = ScrollBarVisibility.Disabled;
            var region=new DockPanel();
            if(column==1){DockPanel.SetDock(footerHost,Dock.Bottom);region.Children.Add(footerHost);}
            region.Children.Add(scroller);
            Place(region,column,2).Margin = column == 0 ? new Thickness(0,0,14,0) : new Thickness(14,0,0,0);
        }
        footerHost.Margin=new Thickness(0,8,0,0);
        SizeChanged+=(_,_)=>FitWindow();
        Draw();
        StartReminders();
    }

    FrameworkElement Place(FrameworkElement element, int col, int row)
    {
        Grid.SetColumn(element,col); Grid.SetRow(element,row);
        layout.Children.Add(element);
        return element;
    }

    static readonly Dictionary<string,SolidColorBrush> brushes = new();
    static SolidColorBrush BrushOf(string value)
    {
        if(brushes.TryGetValue(value,out var brush))return brush;
        brush=new SolidColorBrush(ColorOf(value));
        brush.Freeze();
        return brushes[value]=brush;
    }
    static TextBlock Label(string text, double size = 15, string color = Ink, bool bold = false) => new()
    {
        Text = text, FontSize = size, FontFamily = BodyFont, Foreground = BrushOf(color), TextWrapping = TextWrapping.Wrap,
        FontWeight = size >= 22 ? FontWeights.Bold : bold ? FontWeights.SemiBold : FontWeights.Normal, VerticalAlignment = VerticalAlignment.Center
    };
    static Color ColorOf(string hex) => (Color)ColorConverter.ConvertFromString(hex);
    static Border Surface(UIElement element, int pad=20, int radius=16) => new()
    {
        Background = BrushOf(Panel), BorderBrush = BrushOf("#293034"), BorderThickness = new Thickness(1),
        CornerRadius = new CornerRadius(radius), Padding = new Thickness(pad), Child = element
    };
    static StackPanel Section(StackPanel parent,string caption = "")
    {
        var box = new StackPanel();
        Add(parent,Surface(box),14);
        if(caption.Length > 0) Add(box,Label(caption,18,Ink,true),14);
        return box;
    }
    static DockPanel Line(UIElement start, FrameworkElement end)
    {
        var line = new DockPanel();
        DockPanel.SetDock(end,Dock.Right);
        line.Children.Add(end);
        line.Children.Add(start);
        return line;
    }
    static StackPanel Row(params FrameworkElement[] controls)
    {
        var row = new StackPanel { Orientation = Orientation.Horizontal };
        foreach(var c in controls) { c.Margin = new Thickness(4,0,0,0); row.Children.Add(c); }
        return row;
    }
    static Button ActionButton(string text, Action action, string bg = "#272F33", string fg = Ink)
    {
        var b = new Button { Content = text, Background = BrushOf(bg), Foreground = BrushOf(fg),
            FontWeight = FontWeights.SemiBold, BorderThickness=new Thickness(1), BorderBrush = Brushes.Transparent, Padding = new Thickness(11,8,11,8),
            Cursor = Cursors.Hand, HorizontalContentAlignment = HorizontalAlignment.Center };
        b.Click += (_, _) => { try { action(); } catch (Exception ex) { MessageBox.Show(ex.Message, "Дневник"); } };
        return b;
    }
    static void Add(StackPanel panel, FrameworkElement control, int gap = 12)
    {
        control.Margin = new Thickness(0,0,0,gap);
        panel.Children.Add(control);
    }
    static TextBox Field(string text, int height = 38) => new()
    {
        Text = text, Padding = new Thickness(9,6,9,6), MinHeight = height, Background = BrushOf("#12181B"),
        Foreground = BrushOf(Ink), BorderBrush = BrushOf("#414B51"), CaretBrush = BrushOf(Mint),
        TextWrapping = TextWrapping.Wrap, AcceptsReturn = height > 40
    };
    void FitWindow()
    {
        double width=ActualWidth>0?ActualWidth:Width;
        double height=ActualHeight>0?ActualHeight:Height;
        var automatic=Math.Clamp(Math.Min(width/1450,height/850),1,1.35);
        var scale=Math.Min(width/855,automatic*(data["desktop"]?["large"]?.GetValue<bool>()==true?1.12:1));
        if(layout.LayoutTransform.Value.M11!=scale)layout.LayoutTransform=new ScaleTransform(scale,scale);
    }
    void Draw()
    {
        FitWindow();
        // Keep one view per tab. Editors and time-sensitive forms are rebuilt.
        int key=page==2 ? 20+tab : page;
        object state=page switch {
            0 => (DateTime.Today,selected,month,homeTab),
            2 when tab==2 => (DateTime.Today,year,selected),
            2 when tab==1 => (DateTime.Today,month,selected),
            _ => DateTime.Today
        };
        bool reusable=page==0 || page==2 && tab!=4 || page==3 && settingsTab==0;
        var view=reusable && views.TryGetValue(key,out var saved) && saved.State.Equals(state) ? saved : null;
        if(reusable && view==null)Forget(key);
        SwitchPanel(leftHost,ref center,view?.Left);
        SwitchPanel(rightHost,ref side,view?.Right);
        SwitchPanel(footerHost,ref footer,view?.Footer);
        editing=false;
        leftScroll.ScrollToTop(); rightScroll.ScrollToTop();
        LayoutPage();
        header.Children.Clear();
        if(page==0)
        {
            var dates=(DateTime.Today,month,selected);
            if(bandState!=dates)
            {
                monthBand.Children.Clear();
                MonthStrip();
                bandState=dates;
            }
            header.Children.Add(monthBand);
        }
        if(page==1) Add(header,Label("Записи",25,Ink,true),0);
        if(page==2) PageTabs("Аналитика",["Главное","Месяцы","Год","Таблетки","Подробно"],tab,i=>tab=i);
        if(page==3) PageTabs("Настройки",["Дневник","Отчёты и данные","Тесты","Профилактика"],settingsTab,i=>settingsTab=i);
        if(page==2 && tab==0){to=DateTime.Today;from=to.AddDays(-29);}
        if(view!=null)return;
        if(page==0) Home();
        if(page==1) Record();
        if(page==2) Analytics();
        if(page==3) Settings();
        if(reusable)views[key]=new View(state,center,side,footer);
    }
    void LayoutPage()
    {
        bool home=page==0 && !editing;
        layout.ColumnDefinitions[0].Width=new GridLength(home?1.68:page==1&&!editing?1.45:1.13,GridUnitType.Star);
        layout.ColumnDefinitions[1].Width=new GridLength(1,GridUnitType.Star);
        newEntry.IsEnabled=!editing;
        newEntry.Opacity=editing?.45:1;
        newEntry.ToolTip=home?$"Добавить за {selected:d MMMM}":"Добавить за сегодня";
        for(int i=0;i<navigation.Count;i++)
        {
            var b=navigation[i];
            b.Background=BrushOf(page==i?"#203831":"#121618");
            foreach(TextBlock text in ((StackPanel)b.Content).Children)text.Foreground=BrushOf(page==i?Mint:Muted);
        }
    }

    static WrapPanel TabRow(string[] names,int current,Action<int> change)
    {
        var row=new WrapPanel();
        for(int i=0;i<names.Length;i++)
        {
            int target=i;
            var b=ActionButton(names[i],()=>change(target),current==i?"#203831":"#121618",current==i?Mint:Muted);
            b.Margin=new Thickness(0,0,4,2);
            row.Children.Add(b);
        }
        return row;
    }
    void PageTabs(string title,string[] names,int current,Action<int> change)
    {
        var label=Label(title,23,Ink,true);
        label.Margin=new Thickness(0,0,24,0);
        var band=new DockPanel();
        band.Children.Add(label);
        band.Children.Add(TabRow(names,current,i=>{change(i);Draw();}));
        Add(header,band,0);
    }

    IEnumerable<JsonNode> InMonth(DateTime month) =>
        (byMonth??=All.ToLookup(x=>MonthOf(Diary.Date(x))))[MonthOf(month)];

    static string Tone(double value) => value switch
    {
        <= 0 => "#B04A62", <= .4 => "#F2D06B", <= .7 => "#F6A055", _ => Coral
    };
    void Commit(JsonObject copy)
    {
        Diary.Write(file,copy);
        data = copy;
        foreach(int key in views.Keys.ToArray())Forget(key);
        byMonth=null;bandState=null;
        Draw();
    }
}
