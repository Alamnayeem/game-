using System.Runtime.InteropServices;
namespace PocketGamepad.Receiver;

/// <summary>Injects keyboard/mouse input with the documented Win32 SendInput API. This is NOT a virtual XInput device.</summary>
public sealed class InputInjector : IDisposable
{
    const uint INPUT_MOUSE = 0, INPUT_KEYBOARD = 1;
    const uint KEYEVENTF_EXTENDEDKEY = 1, KEYEVENTF_KEYUP = 2, KEYEVENTF_SCANCODE = 8;
    const uint MOUSEEVENTF_MOVE = 1, LDOWN = 2, LUP = 4, RDOWN = 8, RUP = 0x10, MDOWN = 0x20, MUP = 0x40, WHEEL = 0x800;

    [StructLayout(LayoutKind.Sequential)] struct MOUSEINPUT { public int dx, dy; public uint mouseData, dwFlags, time; public IntPtr dwExtraInfo; }
    [StructLayout(LayoutKind.Sequential)] struct KEYBDINPUT { public ushort wVk, wScan; public uint dwFlags, time; public IntPtr dwExtraInfo; }
    [StructLayout(LayoutKind.Explicit)] struct InputUnion { [FieldOffset(0)] public MOUSEINPUT mi; [FieldOffset(0)] public KEYBDINPUT ki; }
    [StructLayout(LayoutKind.Sequential)] struct INPUT { public uint type; public InputUnion u; }

    [DllImport("user32.dll", SetLastError = true)] static extern uint SendInput(uint n, INPUT[] inputs, int size);
    [DllImport("user32.dll")] static extern uint MapVirtualKey(uint code, uint mapType);

    readonly object _lock = new();
    readonly HashSet<ushort> _heldKeys = new();
    readonly HashSet<byte> _heldMouse = new();
    readonly short[] _axis = new short[4];
    readonly System.Threading.Timer _mouseTimer;
    public double MouseSensitivity { get; set; } = 14.0; // pixels per 8 ms tick at full deflection
    public double StickThreshold { get; set; } = 0.35;

    public InputInjector() { _mouseTimer = new System.Threading.Timer(_ => PumpRightStick(), null, 8, 8); }

    static bool IsExtended(ushort vk) => (vk >= 0x21 && vk <= 0x28) || vk == 0x2D || vk == 0x2E || vk == 0x6F || vk == 0xA3 || vk == 0xA5;

    public void Key(ushort vk, bool down)
    {
        lock (_lock)
        {
            if (down) { if (!_heldKeys.Add(vk)) return; } else if (!_heldKeys.Remove(vk)) return;
            SendKey(vk, down);
        }
    }

    void SendKey(ushort vk, bool down)
    {
        uint flags = KEYEVENTF_SCANCODE | (down ? 0u : KEYEVENTF_KEYUP) | (IsExtended(vk) ? KEYEVENTF_EXTENDEDKEY : 0u);
        var i = new INPUT { type = INPUT_KEYBOARD };
        i.u.ki = new KEYBDINPUT { wVk = 0, wScan = (ushort)MapVirtualKey(vk, 0), dwFlags = flags };
        SendInput(1, new[] { i }, Marshal.SizeOf<INPUT>());
    }

    public void MouseButton(byte button, bool down)
    {
        lock (_lock)
        {
            if (down) { if (!_heldMouse.Add(button)) return; } else if (!_heldMouse.Remove(button)) return;
            uint f = button switch { 1 => down ? LDOWN : LUP, 2 => down ? RDOWN : RUP, _ => down ? MDOWN : MUP };
            SendMouse(0, 0, 0, f);
        }
    }

    public void MouseMove(int dx, int dy) { if (dx != 0 || dy != 0) SendMouse(dx, dy, 0, MOUSEEVENTF_MOVE); }
    public void Scroll(int delta) => SendMouse(0, 0, unchecked((uint)delta), WHEEL);

    static void SendMouse(int dx, int dy, uint data, uint flags)
    {
        var i = new INPUT { type = INPUT_MOUSE };
        i.u.mi = new MOUSEINPUT { dx = dx, dy = dy, mouseData = data, dwFlags = flags };
        SendInput(1, new[] { i }, Marshal.SizeOf<INPUT>());
    }

    /// <summary>Axis ids: 0 LX, 1 LY, 2 RX, 3 RY. Left stick -> W/A/S/D keys; right stick -> mouse movement.</summary>
    public void SetAxis(int id, short value)
    {
        lock (_lock) _axis[id] = value;
        if (id == 0) { Digital(0x41, value < -StickThreshold * 32767); Digital(0x44, value > StickThreshold * 32767); }
        else if (id == 1) { Digital(0x57, value < -StickThreshold * 32767); Digital(0x53, value > StickThreshold * 32767); }
    }

    void Digital(ushort vk, bool on) => Key(vk, on);

    void PumpRightStick()
    {
        short rx, ry;
        lock (_lock) { rx = _axis[2]; ry = _axis[3]; }
        if (rx == 0 && ry == 0) return;
        MouseMove((int)Math.Round(rx / 32767.0 * MouseSensitivity), (int)Math.Round(ry / 32767.0 * MouseSensitivity));
    }

    /// <summary>Called on every disconnect/shutdown so nothing stays stuck.</summary>
    public void ReleaseAll()
    {
        lock (_lock)
        {
            foreach (var vk in _heldKeys.ToArray()) SendKey(vk, false);
            _heldKeys.Clear();
            foreach (var b in _heldMouse.ToArray()) SendMouse(0, 0, 0, b switch { 1 => LUP, 2 => RUP, _ => MUP });
            _heldMouse.Clear();
            Array.Clear(_axis);
        }
    }

    public void Dispose() { _mouseTimer.Dispose(); ReleaseAll(); }
}
