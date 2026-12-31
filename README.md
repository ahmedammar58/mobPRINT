# mobPRINT

Print directly from an Android phone to a **Canon CAPT laser printer** over a
USB OTG cable. No PC, no router, no print server, no root.

**Status: v0.4.9.** The CAPT USB engine was confirmed on a real Canon LBP3100
with v0.3. The v0.4.9 interface, file conversions and Stop action are covered
by host tests and on-device tests (Android 16 emulator). Please report
printer-specific results on the
[issue tracker](https://github.com/ahmedammar58/mobPRINT/issues).

[Download the latest APK](https://github.com/ahmedammar58/mobPRINT/releases/latest) ·
[Report an issue](https://github.com/ahmedammar58/mobPRINT/issues)

| Print — English | Print — العربية |
|---|---|
| ![English Print screen](screenshots/english.png) | ![Arabic Print screen](screenshots/arabic.png) |
| **Settings — English** | **Settings — العربية** |
| ![English Settings screen](screenshots/settings-english.png) | ![Arabic Settings screen](screenshots/settings-arabic.png) |

## What’s new in 0.4.9

- **More formats:** PDF, DOCX, TXT, SVG, JPG and PNG (plus any other image
  Android can decode, such as WebP or GIF).
- **Stop printing:** a red Stop Printing button replaces Print while a job is
  running, and stays reachable from either tab. Background preparation stops at
  the next safe point and the printer receives a best-effort cancel.
- **Apple-style interface:** large titles that collapse into a frosted glass
  navigation bar, inset grouped cards, pill switches, segmented controls,
  bottom-sheet pickers with a grabber handle, soft shadows, tab bar with
  outline/filled icons, and full Light/Dark Mode support.
- **Cleaner main screen:** the on-screen command log is gone. **Copy Log** now
  lives in Settings, next to **Language**.
- **Faster back-to-back printing:** prepared PDFs are kept for the session,
  one page is rasterised and compressed ahead while the current sheet prints,
  repeat copies reuse compressed pages, and logging no longer touches the UI
  thread or holds unbounded memory.
- **Crisp app icon and launch theme** for Light and Dark Mode.

## Which phones does it work on?

The APK is **universal** — pure Kotlin/Java, no native libraries — so CPU
architecture does not matter. It works on phones that meet these requirements:

- **Android 8.0 or newer** (API 26+).
- **USB host (OTG) support.** Most modern Android phones have it; some older
  or very low-end phones do not. A few models require enabling OTG in their
  settings.
- A **USB OTG adapter**: USB-C or micro-USB to USB-A female.

The printer is mains-powered; the phone only carries the USB data signals.
Tested on a **realme 11 Pro+** with a **Canon LBP3100**.

## Supported printers

| Printer | USB ID | Status |
|---|---|---|
| Canon LBP3100 / LBP3108 / LBP3150 | `04A9:26DB` | **Confirmed on LBP3100** in v0.3; same CAPT engine for the family |
| Canon LBP3010 / LBP3018 / LBP3050 | `04A9:26DA` | Same engine profile, not yet tested in this app |
| Canon LBP2900 / LBP3000 | `04A9:2676` / `04A9:26B0` | Legacy profile ported from upstream, not yet tested in this app |
| Other CAPT printers | — | Not supported (the protocol/geometry differs) |

## Install

1. Download the APK from the [Releases page](https://github.com/ahmedammar58/mobPRINT/releases/latest).
2. Copy it to the phone and open it. Allow “install unknown apps” for the file
   manager or browser you use.
3. Connect the printer’s USB cable to the phone through the OTG adapter, power
   the printer on, and load A4 paper.
4. Open **mobPRINT** and grant the USB permission prompt.
5. Tap **Test Page**. A test sheet with a border, rules, grey patches and a
   solid bar should print.
6. If it prints, choose a document, then tap **Print**. While a job is running,
   the bottom bar shows **Stop Printing**; the sheet already being printed may
   finish.

If nothing prints, open **Settings → Copy Log**, save the text, and also try
**Engine Mode → LBP2900 Legacy** and **Test Page** again.

The public APK is a minified release build signed with the Android debug
keystore so existing betas can update in place. It is an early beta; a
dedicated release signing key is planned. There is **no network permission** in
the app.

## Supported file formats

| Format | How mobPRINT handles it |
|---|---|
| **PDF** | Sent directly through the 600 dpi rasteriser, with page ranges and copies. |
| **DOCX** | Converted offline to HTML, then laid out into PDF pages. Headings, paragraphs, bold/italic/underline, bullet and numbered lists, tables and embedded images are supported. |
| **TXT** | Paginated into PDF pages. UTF-8 (with or without BOM), UTF-16 and Windows-1256 are recognised; form-feed characters start a new page. |
| **SVG** | Rendered offline to a single PDF page with AndroidSVG, scaled to fit. |
| **JPG / PNG** | Converted to a one-page PDF (EXIF rotation handled). Other image formats Android can decode, such as WebP, GIF and BMP, also work. |

Legacy `.doc` files are not supported; save them as `.docx`. Unsupported files
are rejected with a clear message. The document picker intentionally shows all
files and mobPRINT validates the selection, because some Android file providers
do not report a reliable MIME type.

DOCX output is a clean, print-friendly approximation rather than a pixel-exact
Word rendering: fonts, colours, exact alignment, headers/footers and explicit
page breaks may be simplified. Text files larger than 4 MB are rejected. SVG
features beyond AndroidSVG’s support (for example advanced CSS or filters) may
be skipped.

## Features

- Direct USB host printing through Android’s USB API (OTG), no root.
- Detects Canon CAPT printers and chooses the right engine profile.
- Prints PDF, Word, plain-text and SVG documents and images.
- Built-in test page: rules of increasing weight, grey ramp, solid bar, text.
- Settings: A4 / Letter, fit / actual size, plain / thick / thick H / envelope,
  copies, page range (e.g. `1-3,5`), toner save, engine mode.
- Model-specific page geometry and media bytes from the matching PPD:
  LBP3010 family uses 160-line bands, 13 pt margins, a 592-byte A4 raster line,
  default density 7 and its own media-type codes; LBP2900 keeps 70-line bands
  and its verified values.
- One-tap **Stop Printing** with cooperative cancellation.
- English and Arabic UI with RTL layout; follows the phone language on first
  launch and remembers the in-app choice from Settings.
- Settings includes **Copy Log** (diagnostics stay in memory only) and
  **Source Code**.
- Accepts documents shared from other apps, and opens when the printer is
  plugged in.

## Design

The interface follows Apple’s iOS/iPadOS patterns:

- neutral grouped backgrounds and white cards in Light Mode, true black and
  `#1C1C1E` surfaces in Dark Mode, with Apple System Blue (`#007AFF`) as the
  single primary accent;
- large titles that collapse into a centred inline title over a translucent,
  blurred bar;
- inset grouped lists, hairline separators, continuous-feeling rounded cards,
  iOS-style switches and segmented controls, and bottom sheets with a grabber;
- a bottom tab bar with outline icons when inactive and filled icons when
  active, plus spring-based micro-interactions.

The bars use real backdrop blur on Android 12L+ through Haze, with a translucent
fallback on older devices. Apple’s SF Pro font is proprietary and is not
bundled; the app uses the platform system sans-serif with Apple’s text sizes
and weights.

## Printing faster, sheet after sheet

- A selected non-PDF document is converted **once** and kept for the session,
  including after the job finishes, so pressing Print again is immediate.
- While the printer is busy with one sheet, the next sheet is rasterised and
  HiSCoA-compressed on a background thread.
- Compressed pages are cached (up to four pages) so copies do not repeat the
  expensive 600 dpi work.
- XML/HTML parsing and all conversion work stays off the UI thread.
- Diagnostic logging is bounded and never rendered into a `TextView`, which
  removes the growing UI cost that made repeated jobs sluggish.
- Temporary PDFs are removed after test pages, after the selection changes and
  on the next launch.

## How it works

The LBP3100 family speaks **CAPT**, not PCL or PostScript. Every page is
rasterised to a 600 dpi 1-bit bitmap, dithered, compressed with Canon’s
**HiSCoA** codec and sent over the printer’s USB bulk endpoints by a stateful
CAPT conversation. The `capt-core` module is a Kotlin port of
[captdriver](https://github.com/agalakhov/captdriver) via
[life-battery](https://github.com/zukabus/life-battery).

Two engine profiles are included:

- **LBP2900 / LBP3000** — `CHKSTATUS` then `CHKXSTATUS`, 70-line bands, 5 mm
  margins, verified on real LBP2900 hardware by the upstream project.
- **LBP3010 family** — `CHKXSTATUS` only, the 0x13 GPIO init blob, and the
  LBP3010 PPD’s raster geometry (160-line bands, 13 pt margins, 592-byte A4
  raster line, default density 7, model-specific media codes), matching
  captdriver’s `lbp3010_ops`. The profile closes the CAPT job after each page,
  matching the upstream workaround for multi-page hangs.

The engine mode can be changed in the app for troubleshooting.

## Verification

- **Host protocol checks** (`./gradlew :capt-core:check`): HiSCoA golden
  vectors, the CAPT job state machine for both profiles, LBP3100 status/GPIO
  behaviour, the LBP3010 A4 page-parameter vector, band count, multi-page job
  splitting, cooperative cancellation, and the page-range parser.
- **On-device tests** (`./gradlew :app:connectedDebugAndroidTest`) on an
  Android 16 emulator:
  - test-page PDF → 600 dpi raster → dither → HiSCoA compression;
  - image → PDF;
  - TXT pagination, SVG rendering, PNG/JPEG conversion and DOCX with lists,
    table and an embedded image;
  - the action bar swap from Print to **Stop Printing**, the **Stopping…**
    state, and its return to idle.
- The app has also been checked end-to-end on the emulator for DOCX, TXT, SVG,
  JPG, PNG and PDF selection (release APK); paper-size re-preparation,
  English/Arabic switching and Light/Dark Mode were exercised during testing.
- The new stop/prefetch path has not been re-run on a physical printer in this
  release; hardware reports are very welcome.

## Building from source

Requirements: JDK 17, Android SDK platform 35, build-tools 35.

```powershell
# Windows PowerShell — set JAVA_HOME to your own JDK 17
$env:JAVA_HOME = "C:\path\to\jdk-17"
.\gradlew.bat :capt-core:check :app:assembleDebug

# Minified release APK (signed with the local debug keystore for beta updates)
.\gradlew.bat :capt-core:check :app:assembleRelease
```

```bash
# Linux / macOS
export JAVA_HOME=/path/to/jdk-17
./gradlew :capt-core:check :app:assembleDebug
./gradlew :capt-core:check :app:assembleRelease
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`; the
minified release APK is `app/build/outputs/apk/release/app-release.apk`. Device
tests need a connected phone or a running emulator:

```bash
./gradlew :app:connectedDebugAndroidTest
```

## Known limitations

- Only the Canon CAPT printers listed above are supported; other models need
  their own engine parameters.
- The public APK is signed with the debug keystore; a dedicated release signing
  key is on the roadmap.
- v0.4.9 was validated by host tests and on an Android 16 emulator. The CAPT
  USB engine itself was hardware-verified in v0.3; physical-printer validation
  of the new Stop/prefetch code is still recommended.
- Not integrated into Android’s system print dialog (Share → Print) yet.
  Print from inside mobPRINT or share a supported file to it.
- Stop is cooperative: it cannot unprint a sheet that the printer has already
  started.
- DOCX rendering is an approximation (see the format notes above).
- Only A4 and Letter are exposed; A4 is the confirmed size.
- Single-sided only; no manual duplex.
- Diagnostic logs are not displayed on screen; copy them from Settings.

## Credits and licence

GNU GPLv3 — see [LICENSE](LICENSE). This project is not affiliated with or
endorsed by Canon Inc.

Key upstream work and libraries:

- **captdriver** by Alexey Galakhov, Alexei Gordeev and contributors —
  protocol reverse engineering and the HiSCoA format.
- **[mounaiban/captdriver](https://github.com/mounaiban/captdriver)** — PPD
  source and LBP3010-family geometry used by this port.
- **[life-battery](https://github.com/zukabus/life-battery)** — the Kotlin
  CAPT core and Android USB transport this project builds on.
- **[ohmycapT](https://github.com/tereyagburak/ohmycapT)** — additional
  Android CAPT reference.
- **Mammoth** (BSD-2-Clause) — DOCX → HTML parsing.
- **jsoup** (MIT) — HTML parsing for the print renderer.
- **AndroidSVG** (Apache-2.0) — SVG rendering.
- **Haze** (Apache-2.0) — backdrop blur behind navigation bars.
- **Jetpack Compose**, **Material 3 / Material Icons**, **AndroidX
  Activity / Lifecycle / Core** (Apache-2.0).

See [CREDITS.md](CREDITS.md) for details.

---

## بالعربية

تطبيق **mobPRINT** يطبع مباشرة من هاتف أندرويد إلى طابعة Canon CAPT
(مثل LBP3100 / LBP3108 / LBP3150) عبر كابل USB OTG، بدون كمبيوتر ولا راوتر
ولا صلاحيات root.

**الإصدار 0.4.9** يضيف واجهة جديدة بأسلوب iOS مع الوضع الفاتح والداكن، ودعماً
لملفات **PDF و DOCX و TXT و SVG و JPG و PNG**، وزر **إيقاف الطباعة**، وطباعة
أسرع عند تكرار الطباعة. انتقلت **اللغة** و**نسخ السجل** إلى **الإعدادات**،
ولم يعد السجل معروضاً في الشاشة الرئيسية.

**التحميل:** نزّل ملف APK من
[صفحة الإصدارات](https://github.com/ahmedammar58/mobPRINT/releases/latest).

**المتطلبات:** أندرويد 8.0 أو أحدث، ودعم USB Host/OTG، ومحوّل OTG
(USB-C أو micro-USB إلى USB-A)، وطابعة مدعومة. معظم الهواتف الحديثة تدعم
USB Host؛ بعض الهواتف القديمة أو الرخيصة لا تدعمه، وبعضها يحتاج تفعيل خيار
OTG من الإعدادات.

**الاستخدام:** وصّل الطابعة بكابل OTG وشغّلها، افتح التطبيق واسمح بإذن USB،
ثم اضغط **صفحة الاختبار**. إذا طُبعت الصفحة اختر ملفاً واضغط **طباعة**.
أثناء الطباعة يظهر زر **إيقاف الطباعة** بلون أحمر في الشريط السفلي، ويمكنك
الوصول إليه من أي تبويب. قد تكتمل الورقة التي بدأت الطابعة بطباعتها بالفعل.

**الصيغ المدعومة:** PDF، DOCX (عناوين وفقرات وقوائم وجداول وصور)، TXT
(UTF-8 / UTF-16 / Windows-1256)، SVG، JPG وPNG. ملفات `.doc` القديمة غير
مدعومة؛ احفظها بصيغة `.docx`. تحويل DOCX تقريبي من حيث التنسيق الدقيق
والرؤوس والتذييلات وفواصل الصفحات.

إذا فشلت الطباعة افتح **الإعدادات → نسخ السجل** وأرسل النص، وجرّب أيضاً
**وضع المحرك → LBP2900 القديم**. لا يطلب التطبيق إذن الإنترنت.

تم تأكيد عمل محرك الطباعة USB فعلياً على طابعة Canon LBP3100 في الإصدار 0.3.
اختُبرت واجهة وملفات الإصدار 0.4.9 على محاكي أندرويد 16؛ نرحّب بملاحظات
الاختبار على الطابعات الحقيقية.
