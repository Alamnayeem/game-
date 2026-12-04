# Pocket Gamepad Protocol v1

Transport: TCP, default port 38600. Receiver (PC) is always the server.
- Wi-Fi: phone connects to PC LAN IP.
- USB: run `adb reverse tcp:38600 tcp:38600`; phone connects to 127.0.0.1:38600.
  Requires ADB platform-tools + USB debugging authorised. A plain USB cable does NOT expose a gamepad.

All integers big-endian. Frame:

    u16 len      bytes after this field (6..1030)
    u8  version  = 1
    u8  type
    u32 seq      sender's counter, +1 per frame
    ... payload  (len-6 bytes, max 1024)

| type | name | dir | payload |
|---|---|---|---|
| 1 | CHALLENGE | PC->phone | 16 random bytes (nonce) |
| 2 | HELLO | phone->PC | u8 nameLen, name (UTF-8), 32B HMAC-SHA256(key=pairing code UTF-8, msg=nonce) |
| 3 | HELLO_OK | PC->phone | empty |
| 4 | HELLO_FAIL | PC->phone | UTF-8 reason ("auth", "busy") |
| 5 | KEY | phone->PC | u16 Windows virtual-key code (1..254), u8 down(1)/up(0) |
| 6 | AXIS | phone->PC | u8 id (0 LX,1 LY,2 RX,3 RY), i16 value -32767..32767 (Y positive = down) |
| 7 | MOUSE_MOVE | phone->PC | i16 dx, i16 dy (pixels) |
| 8 | MOUSE_BUTTON | phone->PC | u8 button (1 L,2 R,3 M), u8 down/up |
| 9 | SCROLL | phone->PC | i16 wheel delta (120 = one notch) |
| 10 | HEARTBEAT | both | empty; phone sends every 1 s, PC echoes |
| 11 | PROFILE | phone->PC | UTF-8 profile name (max 64 B), informational |
| 12 | BYE | both | empty; safe disconnect |

Rules
- Receiver sends CHALLENGE first; HELLO must arrive within 5 s, else drop.
- Only one session at a time; a second authenticated client gets HELLO_FAIL "busy" (prevents duplicate input when USB and Wi-Fi are both up).
- After HELLO_OK, no frame for 3 s => session dropped.
- Input frames whose seq is not newer than the last accepted (wrap-aware) are ignored.
- Any malformed frame (bad length/version/type/payload size/range) closes the session.
- Max 3000 frames/s per session, else dropped.
- On any session end the receiver releases every held key and mouse button.
- Pairing code: 12 chars from an unambiguous alphabet, generated locally, never sent in clear.
  Limitation: HMAC handshake can be brute-forced offline by someone who captures it; use only on trusted networks.
