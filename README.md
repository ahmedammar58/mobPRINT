# mobPRINT

Print directly from an Android phone to a **Canon CAPT laser printer** over a
USB OTG cable. No PC, no router, no print server, no root.

**Status: working on real hardware.** The v0.3 build printed successfully on a
Canon LBP3100 connected to a phone with a USB OTG cable.

[Download the latest APK](https://github.com/ahmedammar58/mobPRINT/releases/latest) ·
[Report an issue](https://github.com/ahmedammar58/mobPRINT/issues)

| English | العربية |
|---|---|
| ![English UI](screenshots/english.png) | ![Arabic UI](screenshots/arabic.png) |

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
| Canon LBP3100 / LBP3108 / LBP3150 | `04A9:26DB` | **Confirmed on LBP3100** in this project; same CAPT engine for the family |
| Canon LBP3010 / LBP3018 / LBP3050 | `04A9:26DA` | Same engine profile, not yet tested in this app |
| Canon LBP2900 / LBP3000 | `04A9:2676` / `04A9:26B0` | Legacy profile ported from upstream, not yet tested in this app |
| Other CAPT printers | — | Not supported (the protocol/geometry differs) |

## Install

1. Download the APK from the [Releases page](https://github.com/ahmedammar58/mobPRINT/releases/latest).
2. Copy it to the phone and open it. Allow "install unknown apps" for the file
   manager or browser you use.
3. Connect the printer's USB cable to the phone through the OTG adapter, power
   the printer on, and load A4 paper.
4. Open **mobPRINT** and grant the USB permission prompt.
5. Tap **Test page**. A test sheet with a border, rules, grey patches and a
   solid bar should print.
6. If it prints, tap **Choose file**, pick a PDF or image, then **Print**.

If nothing prints: tap **Copy log**, save the text, and also try
**Printer engine mode → LBP2900 legacy** and **Test page** again.

The public APK is currently **debug-signed** (an early beta). There is no
network permission in the app; everything happens over USB.

## Features

- Direct USB host printing through Android's USB API (OTG), no root.
- Detects Canon CAPT printers and chooses the right engine profile.
- Prints PDFs and images (JPEG, PNG, WebP, etc.; EXIF rotation handled).
- Built-in test page: rules of increasing weight, grey ramp, solid bar, text.
- Settings: A4 / Letter, fit / actual size, plain / thick / thick H / envelope,
  copies, page range (e.g. `1-3,5`), toner save, engine mode.
- Model-specific page geometry and media bytes from the matching PPD:
  LBP3010 family uses 160-line bands, 13 pt margins, a 592-byte A4 raster line,
  default density 7 and its own media-type codes; LBP2900 keeps 70-line bands
  and its verified values.
- On-screen command log with one-tap copy, useful for sending a bug report.
- English and Arabic UI with RTL layout; follows the phone language on first
  launch and remembers the in-app choice.
- Accepts PDFs and images shared from other apps, and opens when the printer
  is plugged in.

## How it works

The LBP3100 family speaks **CAPT**, not PCL or PostScript. Every page is
rasterised to a 600 dpi 1-bit bitmap, dithered, compressed with Canon's
**HiSCoA** codec and sent over the printer's USB bulk endpoints by a stateful
CAPT conversation. The `capt-core` module is a Kotlin port of
[captdriver](https://github.com/agalakhov/captdriver) via
[life-battery](https://github.com/zukabus/life-battery).

Two engine profiles are included:

- **LBP2900 / LBP3000** — `CHKSTATUS` then `CHKXSTATUS`, 70-line bands, 5 mm
  margins, verified on real LBP2900 hardware by the upstream project.
- **LBP3010 family** — `CHKXSTATUS` only, the 0x13 GPIO init blob, and the
  LBP3010 PPD's raster geometry (160-line bands, 13 pt margins, 592-byte A4
  raster line, default density 7, model-specific media codes), matching
  captdriver's `lbp3010_ops`. This is the default for `04A9:26DB`. The
  profile closes the CAPT job after each page, matching the upstream
  workaround for multi-page hangs.

The engine mode can be changed in the app for troubleshooting.

## Verification

- Real hardware: confirmed printing on a Canon LBP3100 over USB OTG.
- Host protocol checks (`./gradlew :capt-core:check`): HiSCoA golden vectors,
  the CAPT job state machine for both profiles, LBP3100 status/GPIO behaviour,
  the LBP3010 A4 page-parameter vector and band count, multi-page job
  splitting, and the page-range parser.
- Device pipeline tests (`./gradlew connectedDebugAndroidTest`) cover the
  built-in test-page PDF, PDF rendering → dithering → HiSCoA compression, and
  image-to-PDF conversion.

## Building from source

Requirements: JDK 17, Android SDK platform 35, build-tools 35.

```powershell
# Windows PowerShell — set JAVA_HOME to your own JDK 17
$env:JAVA_HOME = "C:\path\to\jdk-17"
.\gradlew.bat :capt-core:check assembleDebug
```

```bash
# Linux / macOS
export JAVA_HOME=/path/to/jdk-17
./gradlew :capt-core:check assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`.
Device pipeline tests need a connected phone or a running emulator:

```bash
./gradlew connectedDebugAndroidTest
```

## Known limitations

- Only the Canon CAPT printers listed above are supported; other models need
  their own engine parameters.
- The public APK is debug-signed; a release-signed build is on the roadmap.
- Not integrated into Android's system print dialog (Share → Print) yet.
  Print from inside mobPRINT or share a file to it.
- Only A4 and Letter are exposed; A4 is the confirmed size.
- Single-sided only; no manual duplex or dedicated status screen yet.

## Credits and licence

GNU GPLv3 — see [LICENSE](LICENSE). This project is not affiliated with or
endorsed by Canon Inc.

- **captdriver** by Alexey Galakhov, Alexei Gordeev and contributors —
  protocol reverse engineering and the HiSCoA format.
- **[mounaiban/captdriver](https://github.com/mounaiban/captdriver)** — PPD
  source and LBP3010-family geometry used by this port.
- **[life-battery](https://github.com/zukabus/life-battery)** — the Kotlin
  CAPT core and Android USB transport this project builds on.
- **[ohmycapT](https://github.com/tereyagburak/ohmycapT)** — additional
  Android CAPT reference.

See [CREDITS.md](CREDITS.md) for details.

---

## بالعربية

تطبيق **mobPRINT** يطبع مباشرة من هاتف أندرويد إلى طابعة Canon CAPT
(مثل LBP3100 / LBP3108 / LBP3150) عبر كابل USB OTG، بدون كمبيوتر ولا راوتر
ولا صلاحيات root.

**التحميل:** نزّل ملف APK من
[صفحة الإصدارات](https://github.com/ahmedammar58/mobPRINT/releases/latest).

**المتطلبات:** أندرويد 8.0 أو أحدث، ووصل دعم USB Host/OTG، ومحوّل OTG
(USB-C أو micro-USB إلى USB-A)، وطابعة مدعومة. معظم الهواتف الحديثة تدعم
USB Host؛ بعض الهواتف القديمة أو الرخيصة لا تدعمه، وبعضها يحتاج تفعيل خيار
OTG من الإعدادات.

**الاستخدام:** وصّل الطابعة بكابل OTG وشغّلها، افتح التطبيق واسمح بإذن USB،
ثم اضغط **صفحة اختبار**. إذا طبعت الصفحة اختر ملف PDF أو صورة واضغط **طباعة**.
إذا فشل الأمر اضغط **نسخ السجل** وأرسل النص، وجرّب أيضاً
**وضع محرك الطابعة → LBP2900 القديم**.

تم تأكيد عمل التطبيق فعلياً على طابعة Canon LBP3100.
