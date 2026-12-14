# RepidOcr Android — Field Notes

Visual design specification · 2026-12-11

Interaction contract: [Interaction specification](interaction-design-spec.md).

All documentation and source comments use English. Product interface resources support German, English, French, Japanese, Simplified Chinese, and Traditional Chinese. Recognition content is independent of the interface language.

## 1. Direction

**An optical notebook for the everyday. Capture what you see. Keep the words.**

Field Notes gives RepidOcr a recognizable identity through an oversized editorial headline, a small paper fragment, precise crop brackets, and a citron extracted-text strip. The same visual vocabulary connects capture, progress, results, and the archive.

The product scope covers offline image OCR, text-region visualization, block copying, batch queues, export, and local history. Android keeps those capabilities as design targets while developing its own visual identity. Desktop interaction patterns are not directly reusable on a touch-first Android implementation.

The prototype covers eight screens: Home, Camera, Recognizing, Image Result, Text Result, Batch, History, and Settings. The two result studies can switch among Image, Text, and Table. This is a self-contained HTML design prototype; it does not include an Android app, actual camera access, or a working OCR engine.

## 2. Distinctive elements

| Element | Purpose | Application |
| --- | --- | --- |
| Paper fragment + crop bracket + text strip | Express the transformation from image to useful words | Home hero; adapted to camera framing and region selection |
| Editorial headline | Give each task a clear visual entry point | Home, recognition, batch, archive |
| Citron action surface | Make the next primary action obvious | Capture, Copy all, Add images; selected navigation indicator |
| Annotation blue | Separate image inspection from primary actions | Recognition sweep, selected text regions, supporting links |
| Thin rules and open rows | Establish reading rhythm without excessive panels | Text results, archive records, settings |
| Large progress numerals | Make batch status understandable at a glance | Batch processed/total count |

## 3. Palette

The prototype CSS defines the corresponding tokens on `.phone` and `.phone.dark`. All phone screens use the same selected theme; the studio presentation background remains neutral. The camera preview is a sample scene with its own dark overlay treatment.

| Token | Paper / light | Graphite / dark | Role |
| --- | --- | --- | --- |
| `background` | `#F5F4EE` | `#181B17` | Main page |
| `surface` | `#FFFEF9` | `#22261F` | Inputs and elevated content |
| `mutedSurface` | `#EAEAE0` | `#2B3027` | Secondary areas |
| `onSurface` | `#22271E` | `#F2F3E9` | Primary text |
| `onSurfaceVariant` | `#626956` | `#ADB5A1` | Secondary text |
| `outline` | `#D3D6C8` | `#41483A` | Dividers and passive boundaries |
| `primary` | `#DFFF70` | `#DFFF70` | Citron CTA surface |
| `onPrimary` | `#242B18` | `#242B18` | CTA text and icons |
| `annotation` | `#304BCB` | `#ADBAFF` | Interactive annotations and supporting controls |
| `annotationContainer` | `#E8EBFF` | `#30394D` | Selected-region explanation |
| `success` | `#24693E` | `#9BDBAF` | Completed recognition |
| `error` | `#AB3B2B` | `#FFB09C` | Failure and destructive actions |
| `viewer` | `#E5E6DC` | `#10130F` | Image surround |
| `samplePaper` | `#FFFDF5` | `#FFFDF5` | Sample source image; unchanged across themes |
| `samplePaperInk` | `#2A3024` | `#2A3024` | Sample image content |

Citron serves as a filled action surface with dark text. It is not used as small text on a light background. Region annotations on the unmodified source image use image-specific dark blue and green strokes, independently of the app surface palette. Selection changes stroke width and fill, with a textual feedback message.

Before native implementation ships, measure contrast for every interactive boundary, label, state, and image overlay. Decorative rules and unselected image content have different contrast roles from readable app text. Contrast targets are requirements, not a claim of completed accessibility certification.

## 4. Typography, spacing, and shape

| Role | Native target | Behavior |
| --- | --- | --- |
| Main editorial heading | 34–40sp, 500–550 weight, 1.12 line height | Wrap naturally; use locale-specific copy |
| Result heading | 28–31sp, medium weight | Remain readable beside a compact saved-state badge |
| App bar | 17–20sp, medium/semibold | Truncate filenames only; never truncate the page action |
| Result body | 14–16sp, 1.65–1.75 line height | Reading-first; grow with font scaling |
| List title and controls | 13–14sp | Flexible width; no fixed-width text slots |
| Metadata | 11–12sp | Dates, counts, source information |
| Progress numerals | 56–66sp, tabular figures | Use monospace numerals sparingly |

Use Android system sans for the interface. The text in the sample page belongs to the source image, not the app font system. The design board uses locally available fonts with fallbacks and has no external font requests.

- Reference viewport: 390 × 844 CSS pixels; board frames shrink horizontally with the board columns.
- Native spacing follows a 4dp grid: 20dp page insets, 12dp row gaps, 16–24dp section spacing.
- Hero radius: 24dp; primary action: 14dp; image viewer: 16dp; sheets: 25dp top corners.
- Native interaction targets must be at least 48dp even when their visible glyph or switch is smaller.
- Content areas scroll independently of app bars, navigation, and primary bottom actions.
- Account for status/navigation insets and gesture navigation in the native implementation.

## 5. Navigation and screen behavior

### Home

The wordmark combines crop corners with an R. A large localized heading introduces the task. The central paper-to-text illustration makes OCR tangible. Capture and Choose image sit together immediately below it, followed by a short privacy statement and two recent records.

Bottom navigation has Scan, Batch, and History. Settings opens from the header. In the design board, navigation scrolls to the corresponding screen study. Choose image shows a localized preview notice; native implementation should use Android Photo Picker.

### Camera

A drawn page on a desk gives the viewfinder realistic content. A citron framing guide surrounds the page. Back, torch, gallery, and shutter are visible. The preview shutter demonstrates a timed transition to the recognition study and then the result study; it does not capture a real image.

The native app should request camera permission when entering capture, provide permission-denied and unavailable-camera states, and keep gallery import available. Do not present model loading as live camera recognition until that capability exists.

### Recognizing

An original-image preview, a quiet annotation sweep, and two readable process rows communicate finding regions and reading text. Use indeterminate motion when the runtime cannot provide meaningful progress. Do not invent numeric progress or completion estimates.

The cancel action acknowledges the request. Native inference may finish its current synchronous call before cancellation takes effect. Preserve the source and make the next state explicit.

### Result: Image / Text / Table

The top bar shows the source filename. The result title and saved-state badge sit above three text tabs with an underline selection state.

- Image: keep source colors unchanged; expose region selection, block copy, and an inspectable zoom view.
- Text: maintain reading order, generous line height, a larger first block, per-block copy controls, and a fixed Copy all action.
- Table: demonstrate geometric reconstruction in a simple grid. Clearly label the preview as sample output; do not imply every image contains a table.

OCR content remains in its source language when the interface locale changes. Switching the interface locale must not translate the sample document or recognized text.

Copy uses the platform clipboard when available. A fallback dialog exposes selectable text when clipboard access is unavailable. Feedback appears in one bottom toast for four seconds. Export offers working TXT and JSON sample downloads. These interactions demonstrate design behavior, not the completed Android export layer.

### Batch

The processed/total fraction dominates the page. A thin determinate progress bar and smaller done/retry/waiting labels provide context. Rows use small page previews, filenames, and localized statuses. The active row is softly blue-tinted. The retry control changes a failed sample item to queued. Pause changes the preview status and control state.

Native queue rules: waiting → running → done/failed, with retry and cancellation as explicit transitions. Prevent removal of resources used by a running inference. Only show estimated time when measured data supports it.

### History

Use a localized editorial heading, a real search input, All / Photos / Imports filters, day groups, and open list rows. Search and filtering operate on the sample records in the prototype. No matches displays a localized empty-search state.

The native app must distinguish empty history from a database-read failure, and retain already-loaded records if a refresh fails. A delete action requires an explicit confirmation. Keep local history capped according to the product policy; 500 entries is the current design target.

### Settings

Theme and language are real preview controls, available both in the studio toolbar and in the settings study. They update all eight screens immediately. The sample history toggle changes its visible state. Clear history opens a confirmation explanation without deleting anything.

The engine section describes an offline PP-OCRv5 CPU baseline as a proposed integration target. Acceleration options belong here only after runtime, model, and device support have been verified. Do not assume NNAPI, GPU, or OpenCL availability without on-device verification.

The about row opens a localized information sheet. License and model attribution must be audited against the dependencies actually integrated; documented licensing conclusions alone do not settle the Android dependency set.

## 6. Theme behavior

Supported choices: Light / Paper, Dark / Graphite, and Follow system. Product default: Follow system. The studio initially selects Paper to present this study consistently; its System control follows `prefers-color-scheme` and listens for changes.

In Compose, keep a single semantic theme API with separate color schemes and custom tokens for annotations and the image viewer. Persist the preference in DataStore. Resolve system mode through `isSystemInDarkTheme()`. Apply theme changes without losing the current document, tab, selection, search, or scroll position.

Keep source images unchanged. Camera-overlay colors depend on the camera scene, not only the current app theme. Avoid ambient glow and automatic force-dark conversion. Test pressed, selected, disabled, focus, modal, snackbar, and system-bar colors in both themes.

## 7. Internationalization

- Maintain English fallback resources in `res/values/strings.xml` and matching keys in every supported locale.
- Expose Follow device language and every supported explicit locale. Order explicit choices by locale code and display their native names.
- Use Android's per-app locale APIs through the chosen Activity/AppCompat integration; do not claim activity recreation alone is a localization implementation.
- Localize all product UI, including accessibility labels, dates, progress units, failure messages, dialog actions, and clipboard feedback.
- Use plurals for counts and positional placeholders for mixed text/numbers. Use locale-aware date and number formatting; prototype timestamps are sample values.
- Interface language must not translate, rewrite, or relabel recognized source text. Keep source content independent from localized chrome.
- Allow translated text to expand, including long words, diacritics, and different script metrics. Wrap whole options and verify layout at 1.3× and 2× font scale; scroll instead of hiding lower settings rows.
- Use start/end constraints rather than left/right in native UI to support future right-to-left locales.

Centralize UI strings in locale resources with matching keys. Presentation-board headings and documentation follow the project's English documentation policy. Label sample documents as generated test content.

## 8. Icons, motion, and accessibility

The icon set uses embedded SVG line icons with consistent stroke weight. No emoji or external icon/font assets are required. Decorative icons are hidden from assistive technology; controls have accessible labels.

| Event | Motion |
| --- | --- |
| Recognition sweep | Slow 3-second alternating scan line |
| Recognition status | Indeterminate progress when actual progress is unavailable |
| Navigation in design board | Smooth scroll to the related study |
| Copy feedback | Bottom toast, four-second visibility |
| Sheet | Stable bottom sheet, no decorative entrance animation |

`prefers-reduced-motion` disables decorative animation and smooth scrolling. Native implementation must honor equivalent system animation preferences. Status information must remain available without motion or color.

Use visible keyboard focus, programmatic labels, tab selection state, switch state, and modal focus handling. The prototype traps focus in open sheets and supports Escape. Native image regions must be exposed as accessible virtual nodes with text descriptions, because drawn geometry alone is not accessible.

Provide edge-to-edge safe areas, device rotation, 48dp target minimums, and a result image/text split view at expanded widths. The design board is responsive; this does not replace native tablet or font-scaling validation.

## 9. Implementation boundary and verification

This delivery is visual design and browser interaction only. It does not initialize an Android project, connect a model, benchmark inference, capture real images, persist user data, or prove availability of any acceleration provider.

Reference implementation guidance: a Kotlin/Compose UI, an offline OCR service abstraction, original-image coordinate contracts, background inference, and Room/DataStore for local state are reasonable next steps. Runtime and model conversion decisions require a separate feasibility check.

Review Paper and Graphite in every supported locale. Include long labels, diacritics, and CJK text. Verify scrollable content, visible bottom actions, both result modes and table state, copy fallback, export, search filters, retry/pause, settings controls, and reduced motion. Report browser checks separately from Android device validation.

### Recorded browser checks

At the tested desktop browser viewport, all eight frames rendered without horizontal overflow in the tested theme/locale combinations. The tested dictionaries had matching keys, and the sample document remained unchanged across locales. Browser checks covered a subset of supported locales and do not establish full locale coverage.

Nine interaction checks passed: table tab, text tab, empty search, source filter, retry, queue pause, history switch, export sheet with focus placement, and settings changes updating all eight studies. The export check verified the sheet and format controls; file downloads and system clipboard behavior were not part of that automated interaction check.

Calculated contrast ratios for the specified solid-color pairs: light body 13.84:1, light secondary text 5.19:1, dark body 15.54:1, dark secondary text 8.20:1, citron CTA text 13.03:1, light annotation text 5.93:1, and dark annotation text 6.18:1. These checks cover named token pairs, not every rendered pixel, interactive state, or source image.

Browser screenshots were reviewed in both themes. Native Settings checks included localized labels at default and large font scales, including the language options and long backend labels. These bounded checks do not establish full locale coverage. Full accessibility, Android device behavior in every locale, large-font layouts across the full app, clipboard permissions, and inference integration are outside the browser verification scope.
