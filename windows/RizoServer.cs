using System;
using System.Diagnostics;
using System.Drawing;
using System.IO;
using System.Net;
using System.Net.Http;
using System.Net.Sockets;
using System.Reflection;
using System.Runtime.InteropServices;
using System.Threading.Tasks;
using System.Web.Script.Serialization;
using System.Windows.Forms;
using QRCoder;

internal sealed class RizoServerWindow : Form
{
    private static readonly Color Forest = Color.FromArgb(23, 59, 50);
    private static readonly Color Leaf = Color.FromArgb(204, 243, 171);
    private static readonly Color Paper = Color.FromArgb(243, 245, 238);
    private static readonly Color Muted = Color.FromArgb(80, 100, 89);
    private readonly Label status = new Label();
    private readonly Label details = new Label();
    private readonly Button start = new Button();
    private readonly Button stop = new Button();
    private readonly PictureBox qr = new PictureBox { BackColor = Color.White, SizeMode = PictureBoxSizeMode.CenterImage };
    private readonly Label connectionDetails = new Label();
    private readonly Button copyAddress = new Button();
    private string connectionAddress;
    private readonly Timer timer = new Timer { Interval = 1500 };
    private readonly HttpClient http = new HttpClient(new HttpClientHandler
    {
        UseProxy = false,
        AllowAutoRedirect = false
    }) { Timeout = TimeSpan.FromMilliseconds(1250) };
    private readonly string project = FindProject();
    private readonly Uri healthAddress;
    private readonly JavaScriptSerializer json = new JavaScriptSerializer();
    private Process ownedServer;
    private bool refreshing;
    private bool changing;
    private string failure;

    [STAThread]
    private static void Main()
    {
        AppDomain.CurrentDomain.AssemblyResolve += LoadEmbeddedLibrary;
        Application.EnableVisualStyles();
        Application.SetCompatibleTextRenderingDefault(false);
        try
        {
            Application.Run(new RizoServerWindow());
        }
        catch (Exception)
        {
            MessageBox.Show("Rizo Server sozlamalarini o‘qib bo‘lmadi.", "Rizo Server",
                MessageBoxButtons.OK, MessageBoxIcon.Error);
        }
    }

    private RizoServerWindow()
    {
        Text = "Rizo Server";
        Font = new Font("Segoe UI", 10);
        AutoScaleMode = AutoScaleMode.Dpi;
        ClientSize = new Size(520, 522);
        FormBorderStyle = FormBorderStyle.FixedDialog;
        MaximizeBox = false;
        StartPosition = FormStartPosition.CenterScreen;
        BackColor = Paper;
        var port = ReadPort(project);
        healthAddress = new Uri("http://127.0.0.1:" + port + "/health");

        var header = new Panel { Dock = DockStyle.Top, Height = 96, BackColor = Forest };
        header.Controls.Add(MakeLabel("Rizo Server", 24, 16, 460, 39, 22, Color.White, FontStyle.Bold));
        header.Controls.Add(MakeLabel("Rizo Ustanofka AI", 26, 55, 460, 24, 10, Leaf, FontStyle.Regular));

        var card = new Panel { Left = 24, Top = 116, Width = 472, Height = 86, BackColor = Color.White };
        ConfigureLabel(status, "Server tekshirilmoqda…", 15, 12, 440, 26, 13, Forest, FontStyle.Bold);
        ConfigureLabel(details, "", 16, 43, 440, 36, 10, Muted, FontStyle.Regular);
        card.Controls.Add(status);
        card.Controls.Add(details);
        Controls.Add(card);
        Controls.Add(header);

        var connectionCard = new Panel { Left = 24, Top = 216, Width = 472, Height = 218, BackColor = Color.White };
        qr.SetBounds(12, 12, 194, 194);
        connectionCard.Controls.Add(qr);
        connectionCard.Controls.Add(MakeLabel("Telefonni ulash", 228, 22, 220, 32, 14, Forest, FontStyle.Bold));
        ConfigureLabel(connectionDetails, "", 228, 62, 220, 76, 10, Muted, FontStyle.Regular);
        ConfigureButton(copyAddress, "Manzilni nusxalash", 228, 146, 200, Leaf, Forest);
        copyAddress.Click += delegate
        {
            try { if (connectionAddress != null) Clipboard.SetText(connectionAddress); }
            catch (ExternalException) { }
        };
        connectionCard.Controls.Add(connectionDetails);
        connectionCard.Controls.Add(copyAddress);
        Controls.Add(connectionCard);

        ConfigureButton(start, "Ishga tushirish", 24, 452, 224, Leaf, Forest);
        ConfigureButton(stop, "To‘xtatish", 264, 452, 232, Color.White, Forest);
        Controls.Add(start);
        Controls.Add(stop);
        start.Click += async delegate { await StartServerAsync(); };
        stop.Click += async delegate { StopOwnedServer(); failure = null; await RefreshAsync(); };
        timer.Tick += async delegate { await RefreshAsync(); };
        Shown += async delegate { await RefreshAsync(); timer.Start(); };
        FormClosing += delegate
        {
            timer.Stop();
            StopOwnedServer();
            http.Dispose();
            if (qr.Image != null) qr.Image.Dispose();
        };
        Render(null);
    }

    private static Assembly LoadEmbeddedLibrary(object sender, ResolveEventArgs args)
    {
        if (new AssemblyName(args.Name).Name != "QRCoder") return null;
        using (var source = typeof(RizoServerWindow).Assembly.GetManifestResourceStream("RizoQRCoder"))
        {
            if (source == null) return null;
            using (var bytes = new MemoryStream())
            {
                source.CopyTo(bytes);
                return Assembly.Load(bytes.ToArray());
            }
        }
    }

    private async Task<Health> ReadHealthAsync()
    {
        try
        {
            using (var response = await http.GetAsync(healthAddress))
            {
                if (!response.IsSuccessStatusCode) return null;
                var found = json.Deserialize<Health>(await response.Content.ReadAsStringAsync());
                return found != null && found.provider == "VoiceLab" ? found : null;
            }
        }
        catch (HttpRequestException) { return null; }
        catch (TaskCanceledException) { return null; }
        catch (ArgumentException) { return null; }
        catch (InvalidOperationException) { return null; }
    }

    private async Task RefreshAsync()
    {
        if (refreshing || changing || IsDisposed) return;
        refreshing = true;
        try
        {
            var health = await ReadHealthAsync();
            if (!changing && !IsDisposed) Render(health);
        }
        finally { refreshing = false; }
    }

    private async Task StartServerAsync()
    {
        if (changing || project == null) return;
        changing = true;
        failure = null;
        Health health = null;
        Render(null);
        try
        {
            health = await ReadHealthAsync();
            if (health != null || IsDisposed) return;
            var node = FindNode();
            if (node == null)
            {
                failure = "Node.js topilmadi. Rizo serveri uchun Node.js 22 yoki yangirog‘i kerak.";
                return;
            }
            ownedServer = Process.Start(new ProcessStartInfo
            {
                FileName = node,
                Arguments = "--env-file-if-exists=server/.env server/server.mjs",
                WorkingDirectory = project,
                UseShellExecute = false,
                CreateNoWindow = true
            });
            for (var attempt = 0; attempt < 16 && IsRunning(ownedServer); attempt++)
            {
                await Task.Delay(250);
                if (IsDisposed) return;
                health = await ReadHealthAsync();
                if (health != null) return;
            }
            if (!IsDisposed)
            {
                StopOwnedServer();
                failure = "Server ishga tushmadi. Port va server sozlamalarini tekshiring.";
            }
        }
        catch (System.ComponentModel.Win32Exception)
        {
            failure = "Node.js ishga tushmadi.";
        }
        finally
        {
            changing = false;
            if (!IsDisposed) Render(health);
        }
    }

    private void Render(Health health)
    {
        RenderConnection(health == null ? null : GetPhoneAddress(health.lanAddress));
        var owned = IsRunning(ownedServer);
        start.Enabled = project != null && !changing && health == null && !owned;
        stop.Enabled = !changing && owned;
        if (changing)
        {
            status.Text = "Server ishga tushmoqda";
            details.Text = healthAddress.Authority;
        }
        else if (health != null)
        {
            status.Text = health.configured ? "Server ishlayapti" : "Server ishlayapti · kalit kerak";
            details.Text = !health.configured ? "VoiceLab kalitini server/.env fayliga kiriting."
                : !string.IsNullOrEmpty(health.lanAddress) ? "Wi-Fi · " + health.lanAddress
                : owned ? "VoiceLab ovoz xizmati · " + healthAddress.Authority
                : "VoiceLab ovoz xizmati · server boshqa jarayonda ochiq";
        }
        else
        {
            status.Text = "Server to‘xtagan";
            details.Text = failure ?? (project == null
                ? "Ilovani Rizo loyiha papkasi ichiga joylang."
                : "Samsung sinovi uchun serverni ishga tushiring.");
        }
    }

    private void RenderConnection(string address)
    {
        copyAddress.Enabled = address != null;
        connectionDetails.Text = address == null
            ? "QR kod chiqishi uchun serverning Wi-Fi ulanishini yoqing."
            : address + Environment.NewLine + Environment.NewLine +
                "Rizo ilovasida Server sozlamalari orqali QR kodni skanerlang.";
        if (connectionAddress == address) return;
        connectionAddress = address;
        var previous = qr.Image;
        qr.Image = address == null ? null : CreateQrImage(address, qr.ClientSize.Width);
        if (previous != null) previous.Dispose();
    }

    private static Bitmap CreateQrImage(string address, int width)
    {
        using (var generator = new QRCodeGenerator())
        using (var data = generator.CreateQrCode("rizo-server:" + address, QRCodeGenerator.ECCLevel.Q))
        using (var code = new QRCode(data))
            return code.GetGraphic(Math.Max(1, width / data.ModuleMatrix.Count));
    }

    private static string GetPhoneAddress(string lanAddress)
    {
        if (string.IsNullOrWhiteSpace(lanAddress)) return null;
        Uri address;
        IPAddress ip;
        if (!Uri.TryCreate("http://" + lanAddress, UriKind.Absolute, out address)
            || address.AbsolutePath != "/" || address.Query != "" || address.Fragment != "" || address.UserInfo != ""
            || address.Port < 1 || !IPAddress.TryParse(address.Host, out ip) || ip.AddressFamily != AddressFamily.InterNetwork)
            return null;

        var bytes = ip.GetAddressBytes();
        var isLocal = bytes[0] == 10 || (bytes[0] == 172 && bytes[1] >= 16 && bytes[1] <= 31)
            || (bytes[0] == 192 && bytes[1] == 168);
        return isLocal ? address.GetLeftPart(UriPartial.Authority) : null;
    }

    private void StopOwnedServer()
    {
        var child = ownedServer;
        ownedServer = null;
        if (child == null) return;
        try { if (IsRunning(child)) child.Kill(); }
        catch (InvalidOperationException) { }
        catch (System.ComponentModel.Win32Exception) { }
        finally { child.Dispose(); }
    }

    private static bool IsRunning(Process child)
    {
        try { return child != null && !child.HasExited; }
        catch (InvalidOperationException) { return false; }
    }

    private static string FindProject()
    {
        var folder = new DirectoryInfo(AppDomain.CurrentDomain.BaseDirectory);
        while (folder != null)
        {
            if (File.Exists(Path.Combine(folder.FullName, "server", "server.mjs"))) return folder.FullName;
            folder = folder.Parent;
        }
        return null;
    }

    private static int ReadPort(string root)
    {
        var value = Environment.GetEnvironmentVariable("PORT");
        if (value == null && root != null)
        {
            var localEnv = Path.Combine(root, "server", ".env");
            if (File.Exists(localEnv))
            {
                foreach (var line in File.ReadLines(localEnv))
                {
                    var parts = line.Split(new[] { '=' }, 2);
                    if (parts.Length == 2 && parts[0].Trim() == "PORT")
                        value = parts[1].Split('#')[0].Trim().Trim('"', '\'');
                }
            }
        }
        int port;
        return int.TryParse(value, out port) && port > 0 && port <= 65535 ? port : 8787;
    }

    private static string FindNode()
    {
        var standard = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.ProgramFiles), "nodejs", "node.exe");
        if (File.Exists(standard)) return standard;
        using (var resource = typeof(RizoServerWindow).Assembly.GetManifestResourceStream("RizoNodePath"))
        {
            if (resource != null)
            {
                var path = new StreamReader(resource).ReadToEnd().Trim();
                if (File.Exists(path)) return path;
            }
        }
        foreach (var directory in (Environment.GetEnvironmentVariable("PATH") ?? "").Split(Path.PathSeparator))
        {
            try
            {
                var normalized = directory.Trim().Trim('"');
                if (!Path.IsPathRooted(normalized)) continue;
                var path = Path.Combine(normalized, "node.exe");
                if (File.Exists(path)) return path;
            }
            catch (ArgumentException) { }
        }
        return null;
    }

    private static Label MakeLabel(string text, int x, int y, int width, int height, int fontSize, Color color, FontStyle style)
    {
        var label = new Label();
        ConfigureLabel(label, text, x, y, width, height, fontSize, color, style);
        return label;
    }

    private static void ConfigureLabel(Label label, string text, int x, int y, int width, int height, int fontSize, Color color, FontStyle style)
    {
        label.Text = text;
        label.SetBounds(x, y, width, height);
        label.Font = new Font("Segoe UI", fontSize, style);
        label.ForeColor = color;
    }

    private static void ConfigureButton(Button button, string text, int x, int y, int width, Color background, Color color)
    {
        button.Text = text;
        button.SetBounds(x, y, width, 48);
        button.Font = new Font("Segoe UI", 10, FontStyle.Bold);
        button.FlatStyle = FlatStyle.Flat;
        button.FlatAppearance.BorderSize = 0;
        button.BackColor = background;
        button.ForeColor = color;
    }

    public sealed class Health
    {
        public string provider { get; set; }
        public bool configured { get; set; }
        public string lanAddress { get; set; }
    }
}
