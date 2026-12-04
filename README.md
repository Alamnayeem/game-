# POCKET GAMEPAD (Stage 2)

Phone (Android 11+) as a PC controller for Windows 10 using **keyboard/mouse emulation** (Win32 `SendInput`).
This is NOT a virtual Xbox/XInput device; XInput-only games are not supported (no driver is included).
Bengali setup guide: `docs/SETUP_BN.md`. Protocol: `protocol/PROTOCOL.md`. Profile format: `protocol/PROFILE_FORMAT.md`.

## Build
- GitHub Actions: push the repo; workflows `Android APK` (artifact `PocketGamepad-debug-apk`) and `Windows Receiver` (`PocketGamepad-Receiver-win-x64`).
- Local: JDK 17 + Gradle 8.7 -> `gradle -p android-app assembleDebug testDebugUnitTest`; .NET 8 SDK -> `dotnet publish windows-receiver -c Release -r win-x64 --self-contained -p:PublishSingleFile=true`.
- Protocol reference tests: `python3 protocol/test_protocol.py`.

## Architecture
- `android-app`: Kotlin + Compose. `model/` (controls, profiles, JSON, presets, store), `input/ControllerEngine` (pure multi-touch logic), `net/` (protocol codec, TCP client, reconnecting ConnectionManager, QR URI parser), `ControllerView` (custom canvas), `EditorPanel`, `Screens`.
- `windows-receiver`: WinForms (.NET 8) TCP server, HMAC pairing, SendInput injector, tray, log, QR display.

## Security
Local only (TCP 38600, allow on Private networks only). HMAC-SHA256 challenge with a 12-char pairing code; single session; frame/rate limits; held input released on any disconnect. Offline brute-force of a captured handshake is possible: use on trusted networks. The pairing code is stored in plain app/PC storage. No telemetry. Elevation is only needed when the game itself runs as Administrator (Windows UIPI).

## Completed (source written; NOT compiled or run by the author)
Controller screen (2 sticks, D-pad, ABXY, L1/L2/R1/R2, Start/Select, keyboard keys, mouse buttons, scroll, mouse pad; hold/toggle/turbo/combos; multi-touch); layout editor (drag, resize, recolour, opacity, shape, label, add/delete/duplicate/hide/lock, key/mouse assignment, stick dead zone/sensitivity/range/invert, undo/redo/reset, save); profiles (presets, create/rename/duplicate/delete, JSON import/export); Wi-Fi + USB(ADB reverse) connection, QR + manual pairing, auto-reconnect, single-session duplicate prevention; haptics/opacity/size/margin/theme settings; Bengali guide; unit tests (engine multi-touch, JSON/persistence, network over real sockets).

## Not done / not verified
- Nothing has been compiled: Android, C#, and the Kotlin unit tests have never been run. Expect possible compile errors on first CI run.
- No physical-device, USB, ADB, or real-game testing.
- Not implemented: virtual XInput driver; configurable key mapping and device management UI in the receiver (axes map fixed: left stick -> WASD, right stick -> mouse); start-with-Windows option; rotation of controls; pinch-to-resize; IP auto-discovery (QR/manual only); receiver-side unit tests (C#).
