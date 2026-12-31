# Credits and third-party notices

mobPRINT is free software licensed under the **GNU GPLv3** (see `LICENSE`).
It is not affiliated with, endorsed by, or authorised by Canon Inc.

## Upstream work this project builds on

- **[life-battery](https://github.com/zukabus/life-battery)** — the clean Kotlin
  implementation of the Android CAPT core and USB transport. `capt-core` and
  the USB transport in `app` are derived from this project (GPLv3).
- **[captdriver](https://github.com/agalakhov/captdriver)** — the original
  open-source CAPT driver: CAPT protocol reverse engineering, the HiSCoA
  compressor and printer engine behaviour. Copyright (C) 2013 Alexey Galakhov
  and contributors (Vitaliy Tomin, Alexei Gordeev and others). GPLv3.
- **[mounaiban/captdriver](https://github.com/mounaiban/captdriver)** — the
  maintained fork whose protocol documentation and PPD source
  (`src/canon-lbp.drv`) supplied the LBP3010-family geometry and media
  constants used by the `LBP3010` model profile. PPD source copyright
  (C) 2020 Moses Chong. GPLv3.

Protocol reverse-engineering credit also belongs to Nicolas Boichat and
Benoit Bolsee, whose earlier work on Canon CAPT printers is documented in the
captdriver `AUTHORS` and `SPECS` files.

Additional reference and inspiration:
[ohmycapT](https://github.com/tereyagburak/ohmycapT).

## Third-party libraries used by the app

- **Jetpack Compose / Material 3 / Material Icons / AndroidX Activity,
  Lifecycle and Core** — Apache License 2.0.
- **[Haze](https://github.com/chrisbanes/haze)** — Apache License 2.0.
  Backdrop blur behind the top, action and tab bars.
- **[Mammoth for Java](https://github.com/mwilliamson/java-mammoth)** —
  BSD 2-Clause. DOCX-to-HTML parsing.
- **[jsoup](https://jsoup.org/)** — MIT License. HTML parsing for the DOCX
  print renderer.
- **[AndroidSVG](https://github.com/BigBadaboom/androidsvg)** — Apache License
  2.0. SVG rendering.
- **Kotlin coroutines** — Apache License 2.0.

The DOCX-to-PDF layout, plain-text pagination, SVG page fitting and all CAPT
printing code in this repository are original to mobPRINT, apart from the
upstream work credited above.

## Changes in this project

- Android application layer with an Apple HIG-inspired Jetpack Compose
  interface, bilingual English/Arabic UI with RTL, Light/Dark Mode, frosted
  navigation/tab bars, bottom-sheet pickers and a bottom action bar.
- File preparation for PDF, DOCX, TXT, SVG and images, with session caching,
  one-page-ahead raster/compress pipelining and compressed-page reuse for
  copies.
- Cooperative **Stop Printing** support in both the UI and the CAPT job state
  machine, including a best-effort printer cancel sequence.
- Bounded, non-UI diagnostic logging plus a Settings-only **Copy Log** action.
- `ModelProfile` support in `capt-core`: LBP3010-family operation (XSTATUS-only
  polling, GPIO blobs, one CAPT job per page), model-specific page geometry
  and media-type mapping, density defaults, and buffer-level streaming flow
  control.
- Additional protocol verification cases, including multi-page splitting,
  streaming and cancellation.

See `README.md` for build and usage instructions.
