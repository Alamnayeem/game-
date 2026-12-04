using System.Net.NetworkInformation;
using QRCoder;
using System.Net.Sockets;
namespace PocketGamepad.Receiver;

static class Program
{
    [STAThread]
    static void Main()
    {
        ApplicationConfiguration.Initialize();
        Application.Run(new MainForm());
    }
}

sealed class MainForm : Form
{
    const int Port = 38600;
    readonly InputInjector _input = new();
    readonly ReceiverServer _server;
    readonly Label _status = new() { Text = "Stopped", ForeColor = Color.Orange, Font = new Font("Segoe UI", 14, FontStyle.Bold), AutoSize = true };
    readonly TextBox _log = new() { Multiline = true, ReadOnly = true, ScrollBars = ScrollBars.Vertical, Dock = DockStyle.Fill, BackColor = Color.FromArgb(24, 24, 30), ForeColor = Color.Gainsboro };
    readonly Button _toggle = new() { Text = "Start receiver", Width = 150, Height = 34 };
    readonly NotifyIcon _tray = new() { Icon = SystemIcons.Application, Text = "Pocket Gamepad Receiver", Visible = true };
    bool _running;

    public MainForm()
    {
        Text = "Pocket Gamepad Receiver";
        Width = 640; Height = 480; BackColor = Color.FromArgb(18, 18, 24); ForeColor = Color.White;
        string code = LoadOrCreateCode();
        _server = new ReceiverServer(_input, code);
        _server.Log += s => Ui(() => _log.AppendText($"[{DateTime.Now:HH:mm:ss}] {s}\r\n"));
        _server.Status += s => Ui(() => { _status.Text = s; _status.ForeColor = s.StartsWith("Connected") ? Color.LimeGreen : Color.Orange; _tray.Text = ("PocketGamepad: " + s).Substring(0, Math.Min(63, 15 + s.Length)); });

        var top = new FlowLayoutPanel { Dock = DockStyle.Fill, FlowDirection = FlowDirection.TopDown, Padding = new Padding(10) };
        top.Controls.Add(_status);
        top.Controls.Add(new Label { Text = "Pairing code (enter on phone): " + code, AutoSize = true, Font = new Font("Consolas", 12) });
        top.Controls.Add(new Label { Text = "Wi-Fi addresses: " + string.Join(", ", LocalIps().Select(i => $"{i}:{Port}")) + "\r\nUSB: run  adb reverse tcp:38600 tcp:38600  then connect to 127.0.0.1:38600", AutoSize = true });
        top.Controls.Add(_toggle);
        var header = new Panel { Dock = DockStyle.Top, Height = 190 };
        header.Controls.Add(top);
        var qr = new PictureBox { Dock = DockStyle.Right, Width = 190, SizeMode = PictureBoxSizeMode.Zoom, BackColor = Color.White };
        string qrHost = LocalIps().FirstOrDefault() ?? "127.0.0.1";
        qr.Image = MakeQr($"pocketgamepad://{qrHost}:{Port}?code={code}");
        header.Controls.Add(qr);
        Controls.Add(_log); Controls.Add(header);

        _toggle.Click += (_, _) => Toggle();
        _tray.DoubleClick += (_, _) => { Show(); WindowState = FormWindowState.Normal; };
        Resize += (_, _) => { if (WindowState == FormWindowState.Minimized) Hide(); };
        FormClosing += (_, _) => { if (_running) _server.Stop(); _input.Dispose(); _tray.Visible = false; };
        Toggle();
    }

    void Toggle()
    {
        try
        {
            if (_running) { _server.Stop(); _toggle.Text = "Start receiver"; }
            else { _server.Start(Port); _toggle.Text = "Stop receiver"; }
            _running = !_running;
        }
        catch (Exception e) { _log.AppendText("Error: " + e.Message + "\r\n"); }
    }

    void Ui(Action a) { if (IsHandleCreated) BeginInvoke(a); else a(); }

    /// <summary>QR for Wi-Fi pairing: contains LAN IP, port and pairing code. Show it only to your own phone.</summary>
    static Image MakeQr(string text)
    {
        using var gen = new QRCodeGenerator();
        var data = gen.CreateQrCode(text, QRCodeGenerator.ECCLevel.Q);
        var png = new PngByteQRCode(data).GetGraphic(8);
        return new Bitmap(new MemoryStream(png));
    }

    static string LoadOrCreateCode()
    {
        var dir = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.ApplicationData), "PocketGamepad");
        Directory.CreateDirectory(dir);
        var file = Path.Combine(dir, "pairing.txt");
        if (File.Exists(file)) { var c = File.ReadAllText(file).Trim(); if (c.Length == 12) return c; }
        var code = Protocol.NewPairingCode();
        File.WriteAllText(file, code);
        return code;
    }

    static IEnumerable<string> LocalIps() =>
        NetworkInterface.GetAllNetworkInterfaces().Where(n => n.OperationalStatus == OperationalStatus.Up && n.NetworkInterfaceType != NetworkInterfaceType.Loopback)
            .SelectMany(n => n.GetIPProperties().UnicastAddresses).Where(a => a.Address.AddressFamily == AddressFamily.InterNetwork).Select(a => a.Address.ToString());
}
