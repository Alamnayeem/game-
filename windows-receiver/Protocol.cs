using System.Buffers.Binary;
using System.Security.Cryptography;
using System.Text;
namespace PocketGamepad.Receiver;

public enum MsgType : byte { Challenge = 1, Hello = 2, HelloOk = 3, HelloFail = 4, Key = 5, Axis = 6, MouseMove = 7, MouseButton = 8, Scroll = 9, Heartbeat = 10, Profile = 11, Bye = 12 }
public readonly record struct Frame(MsgType Type, uint Seq, byte[] Payload);

public static class Protocol
{
    public const byte Version = 1;
    public const int MaxPayload = 1024;
    public const int BodyHeader = 6;

    public static byte[] Encode(MsgType type, uint seq, ReadOnlySpan<byte> payload)
    {
        if (payload.Length > MaxPayload) throw new ArgumentException("payload too large");
        var buf = new byte[2 + BodyHeader + payload.Length];
        BinaryPrimitives.WriteUInt16BigEndian(buf, (ushort)(BodyHeader + payload.Length));
        buf[2] = Version; buf[3] = (byte)type;
        BinaryPrimitives.WriteUInt32BigEndian(buf.AsSpan(4), seq);
        payload.CopyTo(buf.AsSpan(8));
        return buf;
    }

    public static bool TryDecode(ReadOnlySpan<byte> body, out Frame frame)
    {
        frame = default;
        if (body.Length < BodyHeader || body.Length > BodyHeader + MaxPayload) return false;
        if (body[0] != Version) return false;
        byte t = body[1];
        if (t < 1 || t > 12) return false;
        frame = new Frame((MsgType)t, BinaryPrimitives.ReadUInt32BigEndian(body.Slice(2, 4)), body.Slice(6).ToArray());
        return true;
    }

    public static bool IsNewer(uint seq, uint last) { uint d = unchecked(seq - last); return d != 0 && d < 0x80000000; }

    public static byte[] Mac(string code, byte[] nonce) => HMACSHA256.HashData(Encoding.UTF8.GetBytes(code), nonce);

    public static string NewPairingCode()
    {
        const string alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
        var sb = new StringBuilder();
        for (int i = 0; i < 12; i++) sb.Append(alphabet[RandomNumberGenerator.GetInt32(alphabet.Length)]);
        return sb.ToString();
    }
}
