"""Reference codec + tests for protocol v1 (mirrors Protocol.cs / Protocol.kt byte layout)."""
import struct, hmac, hashlib, unittest
VER, MAXP = 1, 1024
def encode(t, seq, payload=b""):
    if len(payload) > MAXP: raise ValueError("payload")
    return struct.pack(">HBBI", 6 + len(payload), VER, t, seq) + payload
def decode_body(b):
    if not 6 <= len(b) <= 6 + MAXP: return None
    ver, t, seq = struct.unpack(">BBI", b[:6])
    if ver != VER or not 1 <= t <= 12: return None
    return t, seq, b[6:]
def mac(code, nonce): return hmac.new(code.encode(), nonce, hashlib.sha256).digest()
def newer(seq, last): return ((seq - last) & 0xFFFFFFFF) != 0 and ((seq - last) & 0xFFFFFFFF) < 0x80000000

class T(unittest.TestCase):
    def test_roundtrip_key(self):
        f = encode(5, 7, struct.pack(">HB", 0x41, 1))
        self.assertEqual(struct.unpack(">H", f[:2])[0], len(f) - 2)
        t, s, p = decode_body(f[2:]); self.assertEqual((t, s), (5, 7))
        self.assertEqual(struct.unpack(">HB", p), (0x41, 1))
    def test_axis_negative(self):
        t, s, p = decode_body(encode(6, 1, struct.pack(">Bh", 1, -32767))[2:])
        self.assertEqual(struct.unpack(">Bh", p), (1, -32767))
    def test_empty_heartbeat(self):
        self.assertEqual(decode_body(encode(10, 9)[2:]), (10, 9, b""))
    def test_malformed(self):
        self.assertIsNone(decode_body(b"\x01\x05\x00"))                  # short
        self.assertIsNone(decode_body(b"\x02\x05\x00\x00\x00\x01"))      # bad version
        self.assertIsNone(decode_body(b"\x01\x63\x00\x00\x00\x01"))      # unknown type
        self.assertIsNone(decode_body(b"\x01\x05\x00\x00\x00\x01" + b"x" * 1025))  # oversize
        with self.assertRaises(ValueError): encode(5, 1, b"x" * 1025)
    def test_hmac(self):
        n = bytes(range(16)); self.assertEqual(len(mac("ABCDEFGH2345", n)), 32)
        self.assertTrue(hmac.compare_digest(mac("ABCDEFGH2345", n), mac("ABCDEFGH2345", n)))
        self.assertFalse(hmac.compare_digest(mac("ABCDEFGH2345", n), mac("WRONGCODE234", n)))
    def test_seq_wrap(self):
        self.assertTrue(newer(2, 1)); self.assertFalse(newer(1, 2)); self.assertFalse(newer(5, 5))
        self.assertTrue(newer(0, 0xFFFFFFFF))
if __name__ == "__main__": unittest.main(verbosity=2)
