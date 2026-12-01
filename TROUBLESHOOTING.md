# Troubleshooting Guide

## 1. Characters disappear after leaving the app (MIUI / HyperOS / ColorOS / OneUI)
Some Android manufacturers aggressively stop background services even when a foreground notification is active.
- Open **Phone Settings → Apps → Floating Friends → Battery** and select **Unrestricted** (or **No restrictions**).
- On Xiaomi/Redmi/Poco devices, also check **App info → Other permissions → Display pop-up windows while running in the background**.

## 2. "Display Over Other Apps" toggle is greyed out (Android 13/14+ Restricted Settings)
If you installed the APK manually (sideloaded), Android 13+ may temporarily lock sensitive permissions:
1. Open **Phone Settings → Apps → Floating Friends**.
2. Tap the **three-dot menu (⋮)** in the top-right corner.
3. Tap **Allow restricted settings**.
4. Return to Floating Friends and grant the overlay permission normally.

## 3. Characters do not show on Lock Screen or Banking Apps
This is standard Android security behavior (`FLAG_SECURE` / system window layering). Android intentionally blocks third-party overlays on lock screens, permission popups, and protected financial screens.

## 4. Touches near the character
Each character only captures touch events inside its own compact transparent frame. If you want to tap a small button directly underneath a character, simply drag the character aside or tap **Hide** in the Quick Control pill or notification shade.
