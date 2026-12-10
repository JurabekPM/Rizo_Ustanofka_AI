using System;
using System.Diagnostics;
using System.Drawing;
using System.IO;
using System.Net;
using System.Net.Http;
using System.Net.Sockets;
using System.Reflection;
using System.Runtime.InteropServices;
using System.Runtime.Versioning;
using System.Threading.Tasks;
using System.Web.Script.Serialization;
using System.Windows.Forms;
using QRCoder;

[assembly: TargetFramework(".NETFramework,Version=v4.7")]

internal sealed class RizoServerWindow : Form
{
    private const string CopyLabel = "Manzilni nusxalash";
    private readonly Label status = new Label();
    private readonly Label details = new Label();
    private const int StatusGlowPadding = 8;
    private const int ActionSpacing = 12;
    private const string InstanceName = "RizoServer.Installed";
    private static readonly string BundledNode = Path.Combine(AppDomain.CurrentDomain.BaseDirectory, "runtime", "node.exe");
    private readonly ServerMark mark = new ServerMark { BackColor = ServerStyle.Page, TabStop = false };
    private readonly ServerCard statusCard = new ServerCard(ServerStyle.Surface, 16, StatusGlowPadding);
    private readonly ServerStatusDot statusDot = new ServerStatusDot { BackColor = ServerStyle.Surface, TabStop = false };
    private readonly Button start = new ServerButton(ServerAction.Start);
    private readonly Button stop = new ServerButton(ServerAction.Stop);
    private readonly PictureBox qr = new PictureBox
    {
        AccessibleName = "Rizo Server QR kodi",
        BackColor = Color.White,
        SizeMode = PictureBoxSizeMode.CenterImage,
    };
    private readonly Label qrPlaceholder = new Label();
    private readonly Label connectionDetails = new Label();
    private readonly Label addressLabel = new Label();
    private readonly ServerButton copyAddress = new ServerButton(ServerAction.Copy);
    private readonly ToolTip copyHint = new ToolTip();
    private readonly NotifyIcon tray = new NotifyIcon();
    private readonly ContextMenuStrip trayMenu = new ContextMenuStrip();
    private readonly ToolStripMenuItem trayStop = new ToolStripMenuItem("Serverni to‘xtatish");
    private readonly LinkLabel settings = new LinkLabel();
    private bool exiting;
    private bool trayTipShown;
    private string connectionAddress;
    private readonly Timer timer = new Timer { Interval = 1500 };
    private readonly Timer copyFeedback = new Timer { Interval = 1700 };
    private readonly Timer motion = new Timer { Interval = 33 };
    private readonly Stopwatch motionClock = new Stopwatch();
    private bool serverActive;
    private Color statusGlow = ServerStyle.Success;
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
            if (!File.Exists(BundledNode))
            {
                Application.Run(new RizoServerWindow(null));
                return;
            }

            using (var showWindow = new System.Threading.EventWaitHandle(
                false, System.Threading.EventResetMode.AutoReset, InstanceName + ".Show"))
            {
                bool firstInstance;
                using (var instance = new System.Threading.Mutex(false, InstanceName, out firstInstance))
                {
                    if (firstInstance) Application.Run(new RizoServerWindow(showWindow));
                    else showWindow.Set();
                }
            }
        }
        catch (Exception)
        {
            MessageBox.Show("Rizo Server sozlamalarini o‘qib bo‘lmadi.", "Rizo Server",
                MessageBoxButtons.OK, MessageBoxIcon.Error);
        }
    }

    private RizoServerWindow(System.Threading.EventWaitHandle showWindow)
    {
        SuspendLayout();
        Text = "Rizo Server";
        Font = new Font("Segoe UI", 10);
        AutoScaleDimensions = new SizeF(96f, 96f);
        AutoScaleMode = AutoScaleMode.Dpi;
        ClientSize = new Size(640, 486);
        FormBorderStyle = FormBorderStyle.FixedDialog;
        ShowIcon = false;
        MaximizeBox = false;
        StartPosition = FormStartPosition.CenterScreen;
        BackColor = ServerStyle.Page;
        var port = ReadPort(project);
        healthAddress = new Uri("http://127.0.0.1:" + port + "/health");

        BuildLayout();
        tray.Icon = ServerMark.CreateTrayIcon();
        tray.Text = Text;
        trayMenu.Items.Add("Rizo Server’ni ochish", null, delegate { RestoreWindow(); });
        trayStop.Click += async delegate { await StopServerAsync(); };
        trayMenu.Items.Add(trayStop);
        trayMenu.Items.Add(new ToolStripSeparator());
        trayMenu.Items.Add("Chiqish", null, delegate { exiting = true; Close(); });
        tray.ContextMenuStrip = trayMenu;
        tray.DoubleClick += delegate { RestoreWindow(); };
        qr.SizeChanged += delegate { RefreshQrImage(); };
        copyAddress.Click += CopyConnectionAddress;
        copyFeedback.Tick += delegate
        {
            copyFeedback.Stop();
            copyAddress.SetCopied(false);
        };
        start.Click += async delegate { await StartServerAsync(); };
        stop.Click += async delegate { await StopServerAsync(); };
        timer.Tick += async delegate
        {
            if (showWindow != null && showWindow.WaitOne(0)) RestoreWindow();
            await RefreshAsync();
        };
        motion.Tick += delegate { Animate(); };
        VisibleChanged += delegate { UpdateMotion(); };
        Resize += delegate { UpdateMotion(); };
        Shown += async delegate
        {
            await RefreshAsync();
            if (!IsDisposed) timer.Start();
        };
        FormClosed += delegate
        {
            timer.Stop();
            copyFeedback.Stop();
            copyHint.Dispose();
            tray.Visible = false;
            tray.Icon.Dispose();
            tray.Dispose();
            trayMenu.Dispose();
            motion.Stop();
            motionClock.Stop();
            StopOwnedServer();
            http.Dispose();
            if (qr.Image != null) qr.Image.Dispose();
        };
        ResumeLayout(false);
        PerformLayout();
        Render(null);
    }

    protected override void OnFormClosing(FormClosingEventArgs e)
    {
        if (e.CloseReason == CloseReason.UserClosing && !exiting &&
            (serverActive || changing || IsRunning(ownedServer)))
        {
            e.Cancel = true;
            tray.Visible = true;
            Hide();
            if (!trayTipShown)
            {
                trayTipShown = true;
                tray.ShowBalloonTip(2500, Text, "Server fonda ishlayapti. Oynani treydan qayta ochishingiz mumkin.", ToolTipIcon.Info);
            }
        }
        base.OnFormClosing(e);
    }

    private void RestoreWindow()
    {
        Show();
        WindowState = FormWindowState.Normal;
        Activate();
    }

    private async Task StopServerAsync()
    {
        StopOwnedServer();
        failure = null;
        await RefreshAsync();
    }

    private void EditSettings()
    {
        try
        {
            var file = Path.Combine(project, "server", ".env");
            if (!File.Exists(file)) File.Copy(Path.Combine(project, "server", ".env.example"), file);
            Process.Start(new ProcessStartInfo
            {
                FileName = Path.Combine(Environment.SystemDirectory, "notepad.exe"),
                Arguments = "\"" + file + "\"",
                UseShellExecute = true
            });
            return;
        }
        catch (IOException) { }
        catch (UnauthorizedAccessException) { }
        catch (System.ComponentModel.Win32Exception) { }
        MessageBox.Show(this, "Server sozlamalarini ochib bo‘lmadi.", Text,
            MessageBoxButtons.OK, MessageBoxIcon.Error);
    }

    private void BuildLayout()
    {
        mark.SetBounds(26, 21, 50, 50);
        Controls.Add(mark);
        Controls.Add(MakeLabel("Rizo Server", 90, 16, 410, 39, 22, ServerStyle.Text, FontStyle.Bold));
        Controls.Add(MakeLabel("Rizo Ustanofka AI", 92, 56, 408, 21, 10, ServerStyle.Muted, FontStyle.Regular));
        if (project != null && File.Exists(BundledNode))
        {
            ConfigureLabel(settings, "Sozlamalar", 504, 29, 110, 32, 10, ServerStyle.Violet, FontStyle.Bold);
            settings.TextAlign = ContentAlignment.MiddleRight;
            settings.LinkColor = ServerStyle.Violet;
            settings.LinkBehavior = LinkBehavior.HoverUnderline;
            settings.LinkClicked += delegate { EditSettings(); };
            Controls.Add(settings);
        }

        statusCard.SetBounds(26 - StatusGlowPadding, 94 - StatusGlowPadding,
            588 + 2 * StatusGlowPadding, 84 + 2 * StatusGlowPadding);
        statusDot.SetBounds(20 + StatusGlowPadding, 20 + StatusGlowPadding, 24, 24);
        statusCard.Controls.Add(statusDot);
        ConfigureLabel(status, "", 55 + StatusGlowPadding, 13 + StatusGlowPadding,
            513, 27, 13, ServerStyle.Text, FontStyle.Bold);
        ConfigureLabel(details, "", 55 + StatusGlowPadding, 43 + StatusGlowPadding,
            513, 35, 10, ServerStyle.Muted, FontStyle.Regular);
        statusCard.Controls.Add(status);
        statusCard.Controls.Add(details);
        Controls.Add(statusCard);

        var connectionCard = new ServerCard(ServerStyle.Surface, 16);
        connectionCard.SetBounds(26, 194, 588, 216);
        connectionCard.Controls.Add(MakeLabel("Telefonni ulash", 20, 18, 325, 35, 17, ServerStyle.Text, FontStyle.Bold));
        ConfigureLabel(connectionDetails, "", 20, 59, 325, 49, 10, ServerStyle.Muted, FontStyle.Regular);
        connectionCard.Controls.Add(connectionDetails);

        var addressFrame = new ServerCard(ServerStyle.Soft, 9);
        addressFrame.SetBounds(20, 113, 326, 42);
        ConfigureLabel(addressLabel, "", 12, 0, 265, 42, 10, ServerStyle.Text, FontStyle.Regular);
        addressLabel.Font = new Font("Consolas", 11, FontStyle.Regular);
        addressLabel.TextAlign = ContentAlignment.MiddleLeft;
        addressLabel.AccessibleName = "Server manzili";
        addressFrame.Controls.Add(addressLabel);
        ConfigureButton(copyAddress, "", 282, 4, 39, 34, ServerStyle.Soft, 0);
        copyAddress.AccessibleName = CopyLabel;
        copyHint.SetToolTip(copyAddress, CopyLabel);
        addressFrame.Controls.Add(copyAddress);
        connectionCard.Controls.Add(addressFrame);

        var qrFrame = new ServerCard(ServerStyle.Surface, 14);
        qrFrame.SetBounds(370, 15, 192, 186);
        qr.SetBounds(12, 9, 168, 168);
        qrFrame.Controls.Add(qr);
        ConfigureLabel(qrPlaceholder, "QR kod\nhozircha mavjud emas", 15, 60, 162, 64, 10,
            ServerStyle.Muted, FontStyle.Regular);
        qrPlaceholder.TextAlign = ContentAlignment.MiddleCenter;
        qrFrame.Controls.Add(qrPlaceholder);
        connectionCard.Controls.Add(qrFrame);
        Controls.Add(connectionCard);

        ConfigureButton(start, "Ishga tushirish", 456, 428, 158, 42, ServerStyle.Page, 2);
        ConfigureButton(stop, "To‘xtatish", start.Left - ActionSpacing - 134, 428, 134, 42, ServerStyle.Page, 1);
        Controls.Add(stop);
        Controls.Add(start);
    }

    private void CopyConnectionAddress(object sender, EventArgs e)
    {
        if (connectionAddress == null) return;
        try
        {
            Clipboard.SetText(connectionAddress);
            copyAddress.SetCopied(true);
            copyFeedback.Stop();
            copyFeedback.Start();
        }
        catch (ExternalException) { }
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
        var address = health == null ? null : GetPhoneAddress(health.lanAddress);
        RenderConnection(address);
        var owned = IsRunning(ownedServer);
        var canShowStart = !changing && health == null && !owned;
        start.Visible = canShowStart;
        start.Enabled = canShowStart && project != null;
        stop.Left = (canShowStart ? start.Left - (int)Math.Round(ActionSpacing * DeviceDpi / 96f) : start.Right)
            - stop.Width;
        stop.Enabled = !changing && owned;
        trayStop.Enabled = stop.Enabled;
        if (changing)
        {
            status.Text = "Server ishga tushmoqda";
            details.Text = "Server holati tekshirilmoqda…";
            ApplyStatusColors(ServerStyle.Violet, ServerStyle.VioletLight, ServerStyle.VioletLight, ServerStyle.StartingBorder);
        }
        else if (health != null)
        {
            status.Text = health.configured ? "Server ishlayapti" : "Server ishlayapti · kalit kerak";
            details.Text = !health.configured ? "VoiceLab kalitini server/.env fayliga kiriting."
                : address != null ? (owned ? "Telefonni Wi-Fi orqali ulash mumkin." :
                    "Wi-Fi ulanishi tayyor. Serverni boshqa jarayon boshqaryapti.")
                : "Mahalliy server faol. Telefon uchun Wi-Fi ulanishini yoqing.";
            if (health.configured)
                ApplyStatusColors(ServerStyle.Success, ServerStyle.SuccessLight, ServerStyle.ReadyCard, ServerStyle.ReadyBorder);
            else
                ApplyStatusColors(ServerStyle.Alert, ServerStyle.AlertLight, ServerStyle.AlertCard, ServerStyle.AlertBorder);
        }
        else
        {
            status.Text = "Server to‘xtagan";
            details.Text = failure ?? (project == null
                ? "Ilovani Rizo loyiha papkasi ichiga joylang."
                : "Telefonni ulash uchun serverni ishga tushiring.");
            if (failure == null)
                ApplyStatusColors(ServerStyle.Muted, ServerStyle.Disabled, ServerStyle.Surface, ServerStyle.Stroke);
            else
                ApplyStatusColors(ServerStyle.Alert, ServerStyle.AlertLight, ServerStyle.AlertCard, ServerStyle.AlertBorder);
        }
        serverActive = !changing && health != null;
        UpdateMotion();
    }

    private void UpdateMotion()
    {
        if (IsDisposed || Disposing) return;
        if (!serverActive || !Visible || WindowState == FormWindowState.Minimized || !AllowsClientAnimation())
        {
            if (!motion.Enabled) return;
            motion.Stop();
            motionClock.Reset();
            mark.SetPhase(null);
            statusCard.SetGlow(statusGlow, 0f);
        }
        else if (!motion.Enabled)
        {
            motionClock.Restart();
            Animate();
            motion.Start();
        }
    }

    private void Animate()
    {
        var elapsed = motionClock.Elapsed.TotalSeconds;
        var phase = (float)(elapsed % 1.65 * 2 * Math.PI / 1.65);
        var glow = (float)(0.58 + 0.36 * Math.Sin(elapsed * 2 * Math.PI / 2.7));
        mark.SetPhase(phase);
        statusCard.SetGlow(statusGlow, glow);
    }

    private static bool AllowsClientAnimation()
    {
        const uint getClientAreaAnimation = 0x1042;
        int enabled;
        return !SystemParametersInfo(getClientAreaAnimation, 0, out enabled, 0) || enabled != 0;
    }

    [DllImport("user32.dll", EntryPoint = "SystemParametersInfoW")]
    private static extern bool SystemParametersInfo(uint action, uint parameter, out int value, uint flags);

    private void ApplyStatusColors(Color ink, Color halo, Color background, Color outline)
    {
        status.ForeColor = ink;
        statusGlow = ink;
        statusDot.BackColor = background;
        statusDot.SetColors(ink, halo);
        statusCard.SetSurface(background, outline);
    }

    private void RenderConnection(string address)
    {
        var available = address != null;
        copyAddress.Enabled = available;
        qr.Visible = available;
        qrPlaceholder.Visible = !available;
        addressLabel.Text = address ?? "Wi-Fi manzili mavjud emas";
        addressLabel.ForeColor = available ? ServerStyle.Text : ServerStyle.Muted;
        connectionDetails.Text = available
            ? "Rizo ilovasidagi Server sozlamalarida QR kodni skanerlang."
            : "Telefon uchun QR kod server Wi-Fi orqali ochilganda chiqadi.";
        if (connectionAddress == address) return;
        connectionAddress = address;
        copyFeedback.Stop();
        copyAddress.SetCopied(false);
        RefreshQrImage();
    }

    private void RefreshQrImage()
    {
        var width = Math.Min(qr.ClientSize.Width, qr.ClientSize.Height);
        var previous = qr.Image;
        qr.Image = connectionAddress == null || width <= 0 ? null : CreateQrImage(connectionAddress, width);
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
        if (File.Exists(BundledNode)) return BundledNode;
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
        label.BackColor = Color.Transparent;
    }

    private static void ConfigureButton(Button button, string text, int x, int y, int width, int height,
        Color background, int tabIndex)
    {
        button.Text = text;
        button.SetBounds(x, y, width, height);
        button.Font = new Font("Segoe UI", 10, FontStyle.Bold);
        button.BackColor = background;
        button.TabIndex = tabIndex;
    }

    public sealed class Health
    {
        public string provider { get; set; }
        public bool configured { get; set; }
        public string lanAddress { get; set; }
    }
}
