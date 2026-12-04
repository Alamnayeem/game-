# Pocket Gamepad — সম্পূর্ণ সেটআপ গাইড (বাংলা)

> **গুরুত্বপূর্ণ সীমাবদ্ধতা:** এই সিস্টেম আপনার ফোনকে PC-তে **কিবোর্ড ও মাউস** হিসেবে কাজ করায়। এটি আসল Xbox/XInput কন্ট্রোলার নয়। যে গেম শুধু Xbox কন্ট্রোলার চেনে (কিবোর্ড/মাউস সাপোর্ট করে না), সেখানে এটি কাজ করবে না। সব গেমে কাজ করবে—এমন দাবি করা হচ্ছে না।
>
> **টেস্ট অবস্থা:** কোড লেখা হয়েছে, কিন্তু এখনো কোনো আসল ফোন ও PC-তে পরীক্ষা করা হয়নি। প্রথমবার GitHub Actions-এ বিল্ড ব্যর্থ হলে লগ পাঠান, ঠিক করে দেওয়া হবে।

## ১. কী কী লাগবে
- Windows 10 (64-bit) PC
- Android 11 বা নতুন ফোন
- (USB মোডের জন্য) ভালো মানের ডেটা-ক্যাবল এবং ADB platform-tools
- (Wi-Fi মোডের জন্য) ফোন ও PC একই Wi-Fi বা ফোনের হটস্পটে থাকতে হবে। ইন্টারনেট লাগবে না।

## ২. GitHub দিয়ে অ্যাপ বানানো (Android Studio ছাড়া)
1. github.com-এ একটি নতুন repository খুলুন (Private রাখাই ভালো)।
2. ZIP ফাইলটি আপনার PC-তে **Extract** করুন।
3. repository-তে **Add file → Upload files** চাপুন। Extract করা ফোল্ডারের ভেতরের সবকিছু (`android-app`, `windows-receiver`, `protocol`, `docs`, `profiles`, `.github`, `README.md`, `LICENSE`) টেনে এনে ছাড়ুন। **`.github` ফোল্ডারটি অবশ্যই থাকতে হবে**, নইলে বিল্ড চালু হবে না।
4. **Commit changes** চাপুন।
5. উপরের **Actions** ট্যাবে যান। দুটি workflow চলবে: **Android APK** এবং **Windows Receiver**। সবুজ টিক আসা পর্যন্ত অপেক্ষা করুন (৫–১০ মিনিট)।
6. কোনো run-এ ক্লিক করে নিচে **Artifacts** থেকে ডাউনলোড করুন:
   - `PocketGamepad-debug-apk` → ফোনের APK
   - `PocketGamepad-Receiver-win-x64` → PC-র `PocketGamepad.Receiver.exe`
   - `android-unit-test-report` → টেস্টের রিপোর্ট
7. লাল ✗ এলে run খুলে ব্যর্থ ধাপের লেখা কপি করে আমাকে পাঠান।

## ৩. ফোনে APK ইনস্টল
1. APK ফাইল (ZIP থেকে বের করে) ফোনে পাঠান (USB/Bluetooth/Drive)।
2. ফাইলে ট্যাপ করুন। "Install unknown apps" চাইলে অনুমতি দিন।
3. ইনস্টল হলে **Pocket Gamepad** খুলুন। অ্যাপটি আড়াআড়ি (landscape) মোডে চলে।

## ৪. Windows Receiver চালু করা
1. `PocketGamepad.Receiver.exe` ডাবল-ক্লিক করুন। (অ্যাডমিন লাগে না।)
2. Windows Defender/SmartScreen সতর্কতা দিলে **More info → Run anyway** (এটি আপনার নিজের বানানো, সাইন করা নয়)।
3. Windows Firewall জিজ্ঞেস করলে **Private networks** ঠিক রেখে **Allow access** চাপুন। Public networks-এ অনুমতি দেবেন না।
4. উইন্ডোতে দেখবেন: অবস্থা, **১২ অক্ষরের Pairing code**, PC-র IP ঠিকানা (যেমন `192.168.0.12:38600`) এবং একটি **QR কোড**।
5. উইন্ডো মিনিমাইজ করলে ট্রে-তে চলে যায়; ট্রে আইকনে ডাবল-ক্লিক করলে ফিরে আসে।
6. **বিশেষ ক্ষেত্র:** গেমটি "Run as administrator" দিয়ে চললে Windows সাধারণ প্রোগ্রামের ইনপুট ব্লক করে। তখন Receiver-ও Administrator হিসেবে চালাতে হবে।

## ৫. Wi-Fi দিয়ে সংযোগ
1. ফোন ও PC একই Wi-Fi/হটস্পটে রাখুন।
2. অ্যাপে **Wi-Fi** নির্বাচন করুন।
3. **Scan QR** চাপুন (ক্যামেরার অনুমতি দিন) এবং PC-র উইন্ডোর QR স্ক্যান করুন। IP, পোর্ট ও কোড নিজে থেকে বসে যাবে।
   - QR না চললে হাতে লিখুন: PC IP ঠিকানা, পোর্ট `38600`, এবং ১২ অক্ষরের কোড।
4. **Connect** চাপুন। "Connected" দেখালে সফল; PC উইন্ডোতেও "Connected" দেখাবে।
5. সংযোগ কেটে গেলে অ্যাপ নিজে থেকে আবার চেষ্টা করে (১, ২, ৪, ৫ সেকেন্ড বিরতিতে)। ভুল কোড দিলে আর চেষ্টা করে না।

## ৬. USB দিয়ে সংযোগ (ADB)
সাধারণ USB ক্যাবল লাগালেই ফোন গেমপ্যাড হয়ে যায় না। এখানে USB ডিবাগিং ও ADB ব্যবহার হয়।

**ফোনে USB debugging চালু:**
1. Settings → About phone → **Build number**-এ ৭ বার ট্যাপ করুন ("You are now a developer")।
2. Settings → System → **Developer options** → **USB debugging** চালু করুন।
3. USB ক্যাবল দিয়ে ফোন PC-তে লাগান। ফোনে "Allow USB debugging?" এলে **Always allow from this computer** টিক দিয়ে **Allow** চাপুন।

**PC-তে ADB:**
1. Google-এর "SDK Platform-Tools for Windows" ডাউনলোড করে ZIP Extract করুন (যেমন `C:\platform-tools`)।
2. ঐ ফোল্ডারে Shift+ডান-ক্লিক → **Open PowerShell window here**।
3. চালান: `.\adb devices` — ফোনের নামের পাশে `device` লেখা থাকতে হবে। `unauthorized` লেখা থাকলে ফোনের পর্দায় Allow দিন।
4. চালান: `.\adb reverse tcp:38600 tcp:38600` (এটি একবার সফল হলে পরের বার ক্যাবল খুললে আবার চালাতে হয়)।

**অ্যাপে:** **USB (ADB)** নির্বাচন করুন, ১২ অক্ষরের Pairing code দিন (বা Wi-Fi-তে একবার QR স্ক্যান করে রাখুন), তারপর **Connect**। উইন্ডোতে "via USB (ADB)" দেখাবে।

**Wi-Fi ও USB একসাথে:** একই সময়ে শুধু একটি সংযোগ চলে। দ্বিতীয়টি "busy" পায়, ফলে একই ইনপুট দুইবার যায় না।

## ৭. প্রোফাইল ও লেআউট এডিটর
- **Home** স্ক্রিনের ডানে প্রোফাইল তালিকা: GTA, Racing, FPS, Football, Platformer, Custom (ফাঁকা)। এগুলো নমুনা—আপনার গেমের কী-বাইন্ডিং অনুযায়ী বদলে নিন।
- **Play** → কন্ট্রোলার চালু (পূর্ণ পর্দা)। বের হতে উপরের ছোট বারটি **চেপে ধরে রাখুন** (ভুলে বের হওয়া আটকাতে)।
- **Edit** → এডিটর। বাঁ দিকে কন্ট্রোল **টেনে সরান**; ট্যাপ করে বেছে নিলে ডানের প্যানেলে: নাম, আকার, স্বচ্ছতা, রং, আকৃতি, কী/মাউস বরাদ্দ (একাধিক কী = কম্বো), Hold/Toggle/Turbo (ব্যবধান সহ), স্টিকের Dead zone/Sensitivity/Range/Invert, লুকানো, **Lock** (এডিটে সরবে না), Duplicate, Delete।
- **Add control:** Button, Stick, D-pad, Mouse pad। **Undo/Redo/Reset** আছে।
- **Save & play-lock** চাপলে সেভ হয়ে প্লে-লকে ফেরে। **Discard** সেভ-না-করা বদল ফেলে দেয়।
- ⋮ মেনু: Rename, Duplicate, **Export JSON**, Delete। **Import JSON** দিয়ে অন্যের ফাইল আনুন।
- বাম স্টিক = চলা (PC-তে W/A/S/D), ডান স্টিক বা Mouse pad = মাউস/লুক।

## ৮. গেমে ব্যবহার
গেমের Settings → Controls-এ কিবোর্ড/মাউস কী যা, অ্যাপের বোতামে ঠিক সেটাই বরাদ্দ করুন। গেম কিবোর্ড-মাউস সাপোর্ট না করলে এই সিস্টেম কাজ করবে না।

## ৯. সমস্যা সমাধান
| সমস্যা | কারণ ও সমাধান |
|---|---|
| "Wrong pairing code" | PC উইন্ডোর ১২ অক্ষরের কোড ঠিকমতো লিখুন (০/O, ১/I ব্যবহার হয় না)। QR স্ক্যান করা সহজ। |
| Wi-Fi: সময় শেষ/সাড়া নেই | ফোন-PC একই নেটওয়ার্কে আছে? IP ঠিক? Firewall-এ Receiver Private network-এ Allow? কিছু Wi-Fi-তে "AP isolation" থাকে—ফোনের হটস্পট ব্যবহার করে দেখুন। |
| "refused" | Receiver চালু নেই, বা USB-তে `adb reverse tcp:38600 tcp:38600` দেওয়া হয়নি, বা পোর্ট আলাদা। |
| `adb devices` খালি | ক্যাবল বদলান (শুধু চার্জের ক্যাবল নয়), USB mode "File transfer" করুন, USB debugging চালু আছে কিনা দেখুন। |
| `unauthorized` | ফোনে Allow চাপুন; না এলে Developer options → Revoke USB debugging authorizations, আবার লাগান। |
| "PC is busy" | আরেকটি সংযোগ চালু। আগেরটি Disconnect করুন, কয়েক সেকেন্ড অপেক্ষা করুন। |
| কী আটকে থাকে | সংযোগ কাটলে বা অ্যাপ আড়ালে গেলে সব কী/বাটন নিজে ছেড়ে দেওয়া হয়। তবুও আটকালে Receiver-এর Stop চাপুন। |
| গেমে কিছু হয় না | গেম Administrator-এ চললে Receiver-ও Administrator-এ চালান। গেম কিবোর্ড-মাউস সাপোর্ট করে কিনা দেখুন। |
| GitHub বিল্ড লাল | Actions → ব্যর্থ run → ব্যর্থ ধাপের লেখা কপি করে পাঠান। |

## ১০. নিরাপত্তা
শুধু লোকাল নেটওয়ার্কে কাজ করে; ক্লাউড, অ্যাকাউন্ট, বিজ্ঞাপন বা টেলিমেট্রি নেই। পোর্ট 38600 কখনো রাউটারে ইন্টারনেটে ফরোয়ার্ড করবেন না। QR/কোড অন্যকে দেখাবেন না। পাবলিক Wi-Fi-তে ব্যবহার করবেন না।
