# Installation Guide (English)

## Option A: Build & Download Debug APK via GitHub Actions (No Coding Tools Required)

1. Create a new GitHub repository and upload all contents of the `FloatingFriends` folder (ensure `.github/workflows/android-build.yml` is at the root of the repository).
2. Open the **Actions** tab on GitHub.
3. Click **Build Floating Friends Android APK** (triggered automatically on push, or click **Run workflow**).
4. Once the job finishes, open the run summary and download the **FloatingFriends-debug-apk** artifact.
5. Extract the ZIP archive and transfer the `.apk` file to your Android phone (Android 11 or newer).

## Option B: Build Locally in Android Studio

1. Open the `FloatingFriends` folder in Android Studio (Jellyfish / Koala / Ladybug or newer).
2. Let Gradle sync using JDK 17 and Android SDK 35.
3. Connect an Android 11+ phone with USB Debugging enabled (or start an API 30+ emulator) and click **Run**.

## First-Time Setup on Your Phone

1. Install the APK and open **Floating Friends**.
2. Tap **Grant Overlay Permission** and enable **Allow display over other apps** for Floating Friends.
3. Select **Butterfly**, **Bird**, or both on the Home tab.
4. Tap **START FLOATING** (grant Notification permission if prompted on Android 13+).
5. Press Home and open YouTube, Chrome, Facebook, or WhatsApp—your floating companions stay active without blocking touches elsewhere on the screen.
