using System.Buffers.Binary;
using System.Net;
using System.Net.Sockets;
using System.Security.Cryptography;
using System.Text;
namespace PocketGamepad.Receiver;

public sealed class ReceiverServer
{
    readonly InputInjector _input;
    readonly string _code;
    TcpListener? _listener;
    CancellationTokenSource? _cts;
    int _active;
    public event Action<string>? Log;
    public event Action<string>? Status;

    public ReceiverServer(InputInjector input, string pairingCode) { _input = input; _code = pairingCode; }

    public void Start(int port)
    {
        _cts = new CancellationTokenSource();
        _listener = new TcpListener(IPAddress.Any, port);
        _listener.Start();
        Status?.Invoke($"Waiting for phone (port {port})");
        Log?.Invoke($"Listening on TCP {port}");
        _ = AcceptLoop(_cts.Token);
    }

    public void Stop()
    {
        _cts?.Cancel();
        try { _listener?.Stop(); } catch { }
        _input.ReleaseAll();
        Status?.Invoke("Stopped");
        Log?.Invoke("Receiver stopped");
    }

    async Task AcceptLoop(CancellationToken ct)
    {
        while (!ct.IsCancellationRequested)
        {
            try { var c = await _listener!.AcceptTcpClientAsync(ct); _ = Task.Run(() => Handle(c, ct)); }
            catch (OperationCanceledException) { break; }
            catch (Exception e) { if (ct.IsCancellationRequested) break; Log?.Invoke("Accept error: " + e.Message); }
        }
    }

    static async Task<byte[]?> ReadExact(NetworkStream ns, int n, int timeoutMs, CancellationToken ct)
    {
        var buf = new byte[n]; int got = 0;
        using var t = CancellationTokenSource.CreateLinkedTokenSource(ct);
        t.CancelAfter(timeoutMs);
        while (got < n)
        {
            int r = await ns.ReadAsync(buf.AsMemory(got, n - got), t.Token);
            if (r == 0) return null;
            got += r;
        }
        return buf;
    }

    static async Task<Frame?> ReadFrame(NetworkStream ns, int timeoutMs, CancellationToken ct)
    {
        var lenBytes = await ReadExact(ns, 2, timeoutMs, ct);
        if (lenBytes == null) return null;
        int len = BinaryPrimitives.ReadUInt16BigEndian(lenBytes);
        if (len < Protocol.BodyHeader || len > Protocol.BodyHeader + Protocol.MaxPayload) throw new InvalidDataException("bad length");
        var body = await ReadExact(ns, len, timeoutMs, ct);
        if (body == null) return null;
        if (!Protocol.TryDecode(body, out var f)) throw new InvalidDataException("malformed frame");
        return f;
    }

    bool VerifyHello(byte[] p, byte[] nonce, out string name)
    {
        name = "";
        if (p.Length < 1 + 32) return false;
        int nl = p[0];
        if (nl > 64 || p.Length != 1 + nl + 32) return false;
        name = Encoding.UTF8.GetString(p, 1, nl);
        return CryptographicOperations.FixedTimeEquals(p.AsSpan(1 + nl, 32), Protocol.Mac(_code, nonce));
    }

    async Task Handle(TcpClient c, CancellationToken ct)
    {
        using var client = c;
        var remote = (c.Client.RemoteEndPoint as IPEndPoint)?.Address;
        string transport = remote != null && IPAddress.IsLoopback(remote) ? "USB (ADB)" : "Wi-Fi";
        c.NoDelay = true;
        var ns = c.GetStream();
        bool owner = false;
        uint outSeq = 0;
        try
        {
            var nonce = RandomNumberGenerator.GetBytes(16);
            await ns.WriteAsync(Protocol.Encode(MsgType.Challenge, outSeq++, nonce), ct);
            var hello = await ReadFrame(ns, 5000, ct);
            if (hello is not { Type: MsgType.Hello } h || !VerifyHello(h.Payload, nonce, out var name))
            {
                await ns.WriteAsync(Protocol.Encode(MsgType.HelloFail, outSeq++, "auth"u8), ct);
                Log?.Invoke($"Rejected {transport} client: authentication failed");
                return;
            }
            if (Interlocked.CompareExchange(ref _active, 1, 0) != 0)
            {
                await ns.WriteAsync(Protocol.Encode(MsgType.HelloFail, outSeq++, "busy"u8), ct);
                Log?.Invoke($"Rejected {transport} client '{name}': another session is active");
                return;
            }
            owner = true;
            await ns.WriteAsync(Protocol.Encode(MsgType.HelloOk, outSeq++, ReadOnlySpan<byte>.Empty), ct);
            Status?.Invoke($"Connected: {name} via {transport}");
            Log?.Invoke($"Session started: {name} via {transport}");

            uint last = h.Seq; int count = 0; long window = Environment.TickCount64;
            while (!ct.IsCancellationRequested)
            {
                var f = await ReadFrame(ns, 3000, ct);
                if (f == null) break;
                long now = Environment.TickCount64;
                if (now - window >= 1000) { window = now; count = 0; }
                if (++count > 3000) { Log?.Invoke("Rate limit exceeded, dropping session"); break; }
                var fr = f.Value;
                if (fr.Type == MsgType.Bye) break;
                if (fr.Type == MsgType.Heartbeat)
                {
                    await ns.WriteAsync(Protocol.Encode(MsgType.Heartbeat, outSeq++, ReadOnlySpan<byte>.Empty), ct);
                    continue;
                }
                if (!Protocol.IsNewer(fr.Seq, last)) continue; // stale / replayed
                last = fr.Seq;
                if (!Dispatch(fr)) throw new InvalidDataException("invalid payload for " + fr.Type);
            }
        }
        catch (OperationCanceledException) { if (!ct.IsCancellationRequested) Log?.Invoke("Connection timed out (no heartbeat)"); }
        catch (Exception e) when (e is IOException or InvalidDataException or SocketException) { Log?.Invoke("Session error: " + e.Message); }
        finally
        {
            if (owner)
            {
                _input.ReleaseAll();
                Interlocked.Exchange(ref _active, 0);
                Status?.Invoke("Waiting for phone");
                Log?.Invoke("Session ended; all keys and buttons released");
            }
        }
    }

    bool Dispatch(Frame f)
    {
        var p = f.Payload;
        switch (f.Type)
        {
            case MsgType.Key:
                if (p.Length != 3 || p[2] > 1) return false;
                ushort vk = BinaryPrimitives.ReadUInt16BigEndian(p);
                if (vk < 1 || vk > 254) return false;
                _input.Key(vk, p[2] == 1); return true;
            case MsgType.Axis:
                if (p.Length != 3 || p[0] > 3) return false;
                short v = BinaryPrimitives.ReadInt16BigEndian(p.AsSpan(1));
                if (v == short.MinValue) v = -32767;
                _input.SetAxis(p[0], v); return true;
            case MsgType.MouseMove:
                if (p.Length != 4) return false;
                _input.MouseMove(Math.Clamp((int)BinaryPrimitives.ReadInt16BigEndian(p), -500, 500), Math.Clamp((int)BinaryPrimitives.ReadInt16BigEndian(p.AsSpan(2)), -500, 500)); return true;
            case MsgType.MouseButton:
                if (p.Length != 2 || p[0] < 1 || p[0] > 3 || p[1] > 1) return false;
                _input.MouseButton(p[0], p[1] == 1); return true;
            case MsgType.Scroll:
                if (p.Length != 2) return false;
                _input.Scroll(Math.Clamp((int)BinaryPrimitives.ReadInt16BigEndian(p), -1200, 1200)); return true;
            case MsgType.Profile:
                if (p.Length > 64) return false;
                Log?.Invoke("Profile: " + Encoding.UTF8.GetString(p)); return true;
            default: return false; // phone must not send Challenge/Hello/HelloOk/HelloFail after auth
        }
    }
}
