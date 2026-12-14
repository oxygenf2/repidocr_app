# Device screenshots

Published captures use the English app locale on an arm64 test device / Android 16 at
1080×2412, recorded on December 13, 2026. Language choices use their native names.
Home and result captures use a generated English OCR sample.

Each individual PNG crops the original image to `(left=0, top=120, right=1080,
bottom=2352)`, removing the top Android status/notification bar and bottom 60 px
gesture-navigation area. The resulting size is 1080×2232, with no resizing or
changes to recognition content. Published copies replace the source filename
with `sample.png` and remove test timestamps. On cropped 1080×2232 images,
Home metadata is replaced within `(220, 1890, 900, 1960)` with the character
count alone; Result metadata is replaced within `(150, 0, 800, 160)` with the
sample filename. These are privacy edits, not evidence of app behavior changes.
Other controls and recognition content are unchanged. Raw captures remain private.

| Capture | Scope |
| --- | --- |
| [Home: Graphite](home-dark-en.png) / [Paper](home-light-en.png) | English Home and recent OCR summaries |
| [Settings: Graphite](settings-dark-en.png) / [Paper](settings-light-en.png) | Theme, locale, backend options, disabled Apply |
| [Result: Graphite](result-dark-en.png) / [Paper](result-light-en.png) | English sample with OCR outlines |
| [Settings: 2× font](settings-font2-en.png) / [scrolled](settings-font2-scrolled-en.png) | Whole-option wrapping and access to Apply |
| [Licenses and terms](license-light-en.png) | English project-license summary, redistribution obligations, warranty and OCR-result notice |
| [Third-party licenses](third-party-light-en.png) | Offline dependency/model catalog with release and debug scope labels |
| [License and notices](third-party-reader-light-en.png) | Offline reader showing the Android NDK notice collection |

Settings language choices follow locale-code order after Follow device: German,
English, French, Japanese, Simplified Chinese, and Traditional Chinese. The
Settings captures were recorded on December 13, 2026.

[Device gallery](device-gallery.png) is a presentation board made from four
redacted captures resized to 390×806 with Lanczos filtering. Its labels are
outside the screenshots. Large-font captures cover Settings and the Licenses and terms /
Third-party licenses screens; they do not establish large-font coverage of every
screen.
