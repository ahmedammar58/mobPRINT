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

## Changes in this project

- Android application layer, bilingual (English/Arabic) UI, logging, test page
  and image/PDF preparation (`app/`).
- `ModelProfile` support in `capt-core`: LBP3010-family operation (XSTATUS-only
  polling, GPIO blobs, one CAPT job per page), model-specific page geometry
  and media-type mapping, and density defaults.
- Additional protocol verification cases.

See `README.md` for build and usage instructions.
