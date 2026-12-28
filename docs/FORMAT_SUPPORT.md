# File format support

TeleDrive can store and restore arbitrary file types. These are read-only previews, not editors or installers. The current implementation uses existing preview components and loads Office parts only when opened.

| Format | Preview |
|---|---|
| DOCX, DOCM, ODT | Extracted text (not page-perfect layout; embedded macros never run) |
| XLSX, XLSM, ODS | Grid of cell values; formula results are read only if cached |
| PPTX, PPTM, ODP | Slide text in order, not full slide rendering |
| DOC, XLS, PPT, RTF, MOBI, AZW3, DJVU | Open with an installed application |
| SVG (Android) | Coil SVG decoder |
| TIFF, DNG and common RAW types (Android) | Embedded EXIF thumbnail when available; otherwise open externally |
| APKS, APKM, XAPK | Split APK names and, where readable, app icon / package information; never installed or executed |
| ZIP, RAR, 7Z, TAR, GZIP and compressed archive variants | Entry listing when the archive decoder recognizes the format; otherwise open externally |
| CBZ, CBR, CB7 | Archive entry listing where supported; not a comic reader |

Limits: Office XML parts ≤4 MiB each, total ≤24 MiB, up to 16 sheets, 1,000 rows and 100 columns per sheet and 50,000 cells total; slides ≤100 and text ≤256 KiB. Split package base APK inspection uses a temporary local file capped at 48 MiB and removes it after processing. Archive previews are limited to 5,000 entries. No new background work or polling; existing automatic download preferences remain in effect.

File contents remain unchanged. Android image, archive and package parsing depend on the device and file format; unsupported or invalid files remain downloadable and can be opened in a suitable installed viewer.
