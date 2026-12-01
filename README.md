# Floating Friends (Android v1.0)

Floating Friends is a native Kotlin Android application (Android 11+ / API 30+) that renders animated virtual characters (**Butterfly** and **Bird**) as lightweight floating overlays above other apps such as Facebook, YouTube, Chrome, and WhatsApp.

## Key Features

- **Two Independent Animated Characters**:
  - **Butterfly**: Smooth sinusoidal flight, hovering, edge landing and resting, gentle wing-flap idle, sudden surprise darting on double-tap, and responsive finger dragging.
  - **Bird**: Swooping wing flight, bottom/edge perching, horizontal walking, parabolic hopping jumps, curious head-turning (`LOOK_AROUND`), and playful hop-dance reactions.
- **Non-Blocking Floating Overlays**: Each character runs in its own compact transparent `WindowManager` window (`TYPE_APPLICATION_OVERLAY`), so tapping anywhere outside a character passes touches directly through to the app underneath.
- **Full Customization**: Size, movement speed, animation speed, opacity, instance count (1–5), movement behaviors (`Natural`, `Playful`, `Calm`, `Edge Perch`), and touch reaction toggles.
- **Floating Quick Control Button**: Optional movable mini-button for instant Pause/Resume, Hide/Show, and Stop All from any app.
- **Battery & Performance Optimization**: Battery Saver (18 FPS), Balanced (30 FPS), and Performance (60 FPS) modes, shared `SpriteCache` bitmap memory reuse, and automatic pause when the screen turns off.
- **100% Offline**: No internet connection, no login, no ads, and no paid SDKs.
- **Extensible Character Architecture**: Built around the `FloatingCharacter` interface and `CharacterFactory` registry so new characters can be added cleanly in future versions.

## Building via GitHub Actions

1. Push this repository to GitHub (branch `main` or `master`).
2. Open the **Actions** tab in your GitHub repository.
3. Run or inspect the **Build Floating Friends Android APK** workflow.
4. Once complete, download the **FloatingFriends-debug-apk** artifact ZIP from the workflow summary page.

## Documentation

- [English Installation Guide](INSTALLATION.md)
- [বাংলা গাইড / Bengali Guide](README-BN.md)
- [Troubleshooting](TROUBLESHOOTING.md)

## Security & Android System Limitations

Android intentionally blocks all `SYSTEM_ALERT_WINDOW` overlays over security-sensitive surfaces such as lock screens, system permission dialogs, biometric prompts, and protected banking/DRM views.
