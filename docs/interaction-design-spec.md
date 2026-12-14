# RepidOcr Android — Interaction Design

Version 1.0 · 2026-12-11 · Field Notes visual direction

All documentation and comments are English. Interface labels support German, English, French, Japanese, Simplified Chinese, and Traditional Chinese. Recognized content never changes when the interface locale changes.

## 1. Scope and delivery

The app targets offline image-to-text recognition, image/region inspection, copying, optional manual text correction, sample geometric table presentation where available, batch queues, local history, and text/JSON export. Camera and gallery are entry points into the same image-review and recognition pipeline.

The walkthrough is a design simulation with sample documents, not a camera or OCR implementation. It uses in-memory state only. Reload resets records, corrections, jobs, and preferences. No real image is imported or uploaded. Its timers illustrate stage transitions; they are not inference performance measurements.

An eight-screen reference board serves as a visual reference only. The single-device walkthrough is authoritative for navigation and state behavior. Android platform behavior below is an implementation contract unless explicitly listed as implemented in the walkthrough.

## 2. Navigation contract

Bottom navigation has three roots: Scan, Batch, and History. Each root retains its scroll position and relevant filter/queue state. Settings is a child of the root that opened it. Camera, Image review, Recognition, and Result are pushed destinations with a known origin.

```mermaid
flowchart TD
    Home[Scan home] --> Camera[Camera]
    Home --> Picker[System Photo Picker]
    Camera --> Review[Review image]
    Picker --> Count{Selection count}
    Count -->|One| Review
    Count -->|Multiple| Queue[Batch queue: waiting]
    Review --> Job[Recognition]
    Job -->|Success| Result[Result: Image / Text / Table]
    Job -->|No text| Empty[No text found]
    Job -->|Failure| Error[Recoverable error]
    Job -->|Cancellation acknowledged| Review
    Empty --> Review
    Error --> Review
    Queue --> Result
    History[History] --> Result
    Result --> Copy[Copy / Export / Share]
    Result --> Correction[Optional text correction]
```

Navigation rules:

| Context | Back / predictive back | State retained |
| --- | --- | --- |
| Sheet/dialog open | Close the top surface first | Underlying page, selection, draft |
| Keyboard open | Let the keyboard consume Back first | Editor/search input |
| Settings | Return to opening root | Theme and locale changes already applied |
| Camera, no capture | Return to caller | Existing queue/history unchanged |
| Review, no changes | Return to entry source | Selected image until flow ends |
| Review, rotation/crop changed | Confirm discard of review changes | Original image remains available |
| Recognition active | Offer Keep recognizing / Cancel recognition | Back never silently cancels native work |
| Result from history | Return to the same history query/filter/position | Current tab and selected region |
| Result from batch | Return to queue and selected item's position | Other jobs continue according to queue state |
| Result from single flow | Return to Scan | Result remains accessible through history if saved |
| Correction with unsaved changes | Offer Keep editing / Discard | No implicit overwrite |
| Root | Apply Android root-back behavior | Never silently delete queued work |

Switching destinations must not launch duplicate recognition, reload models solely for display, or replace the active document with unrelated sample content. A result destination carries a result ID, not just a screen name.

Settings includes a Licenses and terms page. It presents a localized summary of
AGPL-3.0-only, redistribution/source obligations, warranty, OCR limitations, and
third-party license information. The complete English GNU AGPL v3 is
bundled for offline reading in every app language. The full text can be expanded
and collapsed; both the app bar and Android Back return to Settings with its
scroll position and unapplied backend selections retained.
The third-party catalog lists resolved components and their versions, identifies
debug-only dependencies, and opens offline readers for full license and notice
documents. Back returns from a document to the catalog, from the catalog to
Licenses and terms, and then to Settings.

## 3. Data and state ownership

| Entity | Required identity and state | Owner |
| --- | --- | --- |
| Source | Stable source ID, camera/import origin, URI/local copy, orientation, dimensions | Import layer |
| Review draft | Source ID, rotation, crop in source coordinates, dirty flag | Review state |
| Job | Job ID, attempt ID, source, immutable options snapshot, state, save policy | OCR coordinator |
| Result | Result ID, source reference, original blocks, original-pixel polygons, reading order, error details if relevant | Result store |
| Correction | Result ID, optional user text, edit timestamp/version | Result repository |
| History record | Result ID, snapshot reference, local timestamp, preview, source kind | Local database |
| UI state | Route stack, tab, selected region, image transform, per-root scroll, query, filters, selection | Screen state holder |

Corrected text is separate from original OCR blocks. Copy all, TXT export, and text sharing use corrected text when an override exists. Image-region copying always uses the original block content. JSON includes both original blocks and an optional correction. This prevents a correction from falsely acquiring the old OCR geometry.

If an imported URI cannot be retained, acquire a bounded local working copy before queue submission. Never wait until a delayed job starts to discover that access was transient. Respect platform storage and lifecycle rules; do not request broad storage permissions just to use the Photo Picker.

## 4. Acquisition and image review

### Camera

1. Tap Take a photo. Request camera permission only at this point.
2. Granted: show preview. Denied: explain the need and keep Choose image available. Permanently denied: offer Open app settings without repeating prompts.
3. Torch is enabled only if the device reports support. Unsupported hardware produces an unavailable state, not a successful toggle.
4. Shutter captures one image and disables duplicate captures until completion.
5. Successful capture opens Review. Failure stays on Camera with Retry and Gallery alternatives.
6. Camera preview pauses when the app backgrounds; return restores the session only if permissions and hardware remain available.

The prototype permission scenario shows a denial sheet and gallery alternative; its camera is a drawn scene.

### Gallery

Use Android Photo Picker for one or more images. Picker cancellation leaves the caller unchanged. A single valid image opens Review. Multiple valid images are staged in Batch as Waiting and do not auto-start. If invoked from Batch, even one image appends as Waiting.

Handle partial import failures per file: show how many were added and list the rejected files with a reason. A duplicate selection is offered as a new item only after explicit user intent; avoid accidental duplication from repeated picker callbacks.

The prototype uses a checkbox sheet of named sample documents. Selection and queue insertion are real in-memory actions. It does not open the OS picker.

### Review

Display the selected source, Rotate 90°, crop controls, and Recognize. The original is immutable. Rotation/crop are transforms applied for inference; restore result polygons to original image coordinates exactly once.

The prototype demonstrates Rotate 90° and Full page / Center crop presets. It does not implement a draggable crop or real image transformation. Native crop handles support pan/zoom without changing the source data until confirmed.

Recognize accepts a valid draft exactly once, snapshots recognition options and history policy, and opens a Job. Repeated taps are ignored until the accepted job reaches a terminal state. Retake returns to Camera; choosing another source asks to discard a dirty review.

## 5. Recognition state machine

```mermaid
stateDiagram-v2
    [*] --> Preparing
    Preparing --> Detecting
    Detecting --> Reading
    Reading --> Succeeded
    Detecting --> Empty
    Reading --> Empty
    Preparing --> Failed
    Detecting --> Failed
    Reading --> Failed
    Preparing --> CancelRequested
    Detecting --> CancelRequested
    Reading --> CancelRequested
    CancelRequested --> Canceled
    Failed --> Preparing: Explicit retry, new attempt
    Empty --> Preparing: Explicit retry, new attempt
```

### Submission and progress

- A coordinator serializes use of a native engine unless concurrency has been specifically validated.
- Preparing covers local image validation, options/model availability, and preprocessing. Missing models show a concrete error with Retry after repair; they do not trigger an unannounced network download.
- Detecting and Reading use actual stage events. Show indeterminate progress when internal progress is unavailable. Do not display a fabricated percentage or time estimate.
- At completion, save a successful non-empty result once. A failure to save history does not discard a usable recognition result.
- Empty is a successful no-text outcome with Retake, Review image, and Try again. It is not an OCR crash and should not be added as a completed text record.
- Failed explains the actionable category: unreadable image, missing model, resource shortage, or inference failure. Diagnostics are available separately without exposing image content or text in logs.

### Cancellation and race handling

Cancel enters Cancel requested and disables duplicate requests. Queued/preparing work may stop immediately. An in-flight synchronous native call may finish before the cancellation is acknowledged. Show “Stopping after the current step” and keep the UI responsive.

Each completion carries job ID and attempt ID. Ignore callbacks from an obsolete attempt. A cancellation flag accepted before terminal commit prevents result publication and automatic history insertion, even if native inference returns success. If success already committed, cancellation is no longer available; show the result.

After acknowledgment, retain the review draft and offer Retry or Back. Do not automatically navigate a user away from Settings, History, or another task when a background completion arrives. A completion notice can open the matching result explicitly.

The prototype uses cancellable scheduling plus a short acknowledgment timer and job-identity guards. It simulates the delay; it does not claim to interrupt native inference.

## 6. Result interactions

### Image

- Fit the original image within the viewer without altering its colors.
- Pinch zoom and pan share a coordinate transform with detection polygons. Double-tap zooms around the focal point. Reset returns to fit-to-screen.
- Tap a region: select the block, highlight its polygon, and copy its original text. If the view is panning, suppress tap-to-copy until the gesture ends.
- Overlapping regions choose the smallest containing block; offer a block list when ambiguity remains.
- Switching to Text scrolls to the selected block. Switching back highlights the same region.
- TalkBack exposes a region list; image geometry alone is not an accessible control.

### Text and corrections

- Native text is selectable. A copy icon copies one original block. Copy all uses the current full-text override, if any.
- Edit text opens a dedicated editor seeded with current full text. Save applies the override only after successful validation/storage; Cancel leaves the prior version unchanged.
- Empty manual text may be saved intentionally. After saving it, Copy/Export text are disabled with an empty-text explanation; original blocks remain inspectable.
- A dirty editor protects Back and source changes. Theme/locale changes preserve the exact draft, cursor position, document identity, and dirty status.
- Clear correction restores original reading-order text after confirmation. Original OCR data remains immutable.
- Persisting a correction to a saved result updates its search index atomically. A memory-only result remains memory-only.

The walkthrough implements a full-text correction editor and dirty-exit confirmation. Its state is in memory. A native selection-to-geometry editor, spellchecker, or collaborative editing is outside this design.

### Table

Only show a reconstructed table when result analysis supplies one. A document with no table displays a localized explanation and a link back to Text. Do not populate it with unrelated sample rows. Structured-table exports use the table's own data and are a later capability unless implemented separately.

### Copy, export, and share

| Action | Data | Success / failure behavior |
| --- | --- | --- |
| Copy block | Original block string | One four-second bottom confirmation; clipboard receives full text |
| Copy all | Correction if present, otherwise joined original blocks | Disable for empty text; show preview only in feedback |
| TXT export | Same text as Copy all, UTF-8 | Use create-document flow; destination cancellation is neutral |
| JSON export | Source metadata, original blocks, optional correction | Explicit export schema; omit private local URI by default |
| Share text | Current full text | Open Android Sharesheet; recipient selection is user-driven |

Share and export are explicit user actions and may send content outside the app. “Offline OCR” describes inference, not the destinations chosen by the user. Never report share delivery because the share sheet opened. Export reports completion only after the destination write succeeds. Failed writes allow another destination without repeating OCR.

The walkthrough writes sample TXT/JSON browser downloads and exposes a simulated share sheet. Clipboard failure opens selectable text. It does not invoke external recipients automatically.

## 7. Batch queue

### States and counters

Each item is Waiting, Preparing, Detecting, Reading, Cancel requested, Done, Empty, Failed, or Canceled. The queue controller is Idle, Running, Pause requested, Paused, or Finished.

“Processed” means terminal items: Done + Empty + Failed + Canceled. Active work is not counted as processed. Each summary count is derived from actual item state. The total equals all retained queue items; removing a waiting/terminal item updates it immediately. Show no fractional per-image percentage without real runtime evidence.

### Actions

| Action | Rule |
| --- | --- |
| Add images | Append stable-ID Waiting items; keep the current job and order |
| Start | Explicitly start waiting work; one active native call at a time |
| Pause | Stop dispatching new work; let the active item finish, then show Paused |
| Resume | Dispatch the next Waiting item; do not repeat completed work |
| Retry item | Move Failed/Empty/Canceled to Waiting with a new attempt; preserve source and options |
| Open Done | Open that result ID; other work may continue |
| Remove Waiting | Remove immediately; it has not consumed inference resources |
| Remove active item | Unavailable; request cancellation first and wait for acknowledgment |
| Clear terminal items | Explicit action; does not delete saved history |
| Export completed | Include successful results only; disclose excluded/unfinished count |

A failure does not stop unrelated queue items unless the engine itself becomes unusable. An unusable engine pauses dispatch and presents a recovery action. Adding items while paused keeps them paused. A retry while paused remains Waiting until Resume. Distinguish a repeated recognition attempt from duplicate history insertion.

The prototype implements Waiting/Running/Done/Empty/Failed, explicit Start, pause-after-current, Resume, retry, waiting-item removal, completed-result navigation, and derived counts. Batch-item cancellation, clearing terminal items, and bulk export remain documented native targets rather than hidden preview controls.

## 8. History and privacy

Successful recognized results auto-save when history was enabled at submission. Toggling history off applies to future jobs and does not erase existing records. The UI says “Session only” for an unsaved result, “Saving” while writing, “Saved locally” only after success, and “Could not save” with Retry on storage failure.

Search matches original recognized text plus saved corrections and optional user title. It never searches app UI strings or any content other than the user's recognized text, corrections, and titles. Source filters intersect the current query. Search has a clear action; no matches differs from an empty archive.

Store local timestamps, display them in the active locale, and regroup day headings at midnight. Preserve query/filter/scroll when opening and returning from a result. New recognition may update the list without replacing the current search input.

Single-result deletion opens a confirmation. Deleting removes the local record and snapshot according to reference ownership; the current in-memory result can remain inspectable as Session only. Clear history states the number of records affected, excludes live jobs, and requires explicit confirmation. It must not delete current native-inference resources.

Native storage errors show Retry and retain the previous successful list. Never convert a failed database read into “No history.” Enforce the most-recent-500 policy after successful insertion, protecting resources still in use. Explain that eviction affects local history, not files explicitly exported by the user.

The walkthrough supports confirmed single deletion and clear-all on sample records. These actions affect only its memory. History-read failure can be injected from the scenario controls; Retry restores the same records rather than fabricating an empty list.

## 9. Preferences and localization

- Theme choices: Follow system, Paper/light, Graphite/dark. Product default: Follow system. Native values persist immediately in DataStore; the walkthrough resets on reload.
- Language choices: Follow device, German, English, French, Japanese, Simplified Chinese, and Traditional Chinese. Product default: Follow device. English is the fallback resource locale. The native app exposes all explicit locales and device resolution in Settings. Prototype locale coverage is limited and does not establish native coverage.
- Changing theme or language keeps route, document, task IDs, queue, editor draft, selection, query, and scroll. It neither restarts OCR nor re-translates recognized content.
- Model/backend options, if later added, use Apply to accept validated options for future jobs. Running jobs retain their option snapshot. Unsupported accelerators never appear as working choices.
- History policy changes save immediately. Provide clear text that existing history is retained.
- Localize accessibility names, counts/plurals, date/time, errors, destructive confirmations, permission guidance, and clipboard fallback. Native layouts support 2× font scaling with scrolling and 48dp touch targets.

## 10. Lifecycle and background contract

| Event | Native behavior |
| --- | --- |
| Rotation / configuration change | Recreate views, retain coordinator and screen state; no duplicate submission |
| App backgrounded | Release camera; running native work may finish; defer dispatch of the next item unless an approved background execution path exists |
| Return to foreground | Reconcile persisted item state; offer Resume for pending work |
| Process death | Restore pending queue/source references; mark previously active work Interrupted, never silently Done |
| Source no longer accessible | Item-level error with Replace image / Remove; no endless retry loop |
| Low-memory pressure | Release viewers/model buffers where safe; preserve sources and completed data |
| Notification support | Use only when a compliant background/foreground execution design exists; never promise guaranteed background OCR from this prototype |

Long-running background OCR, foreground-service permissions, WorkManager strategy, and notification UX require platform implementation verification. The HTML timer simulation is foreground demo logic and must not be treated as a background-execution architecture.

## 11. Error and empty-state recovery matrix

| Trigger | User-visible state | Primary recovery | Secondary path |
| --- | --- | --- | --- |
| Camera denied | Permission explanation | Choose image | Open app settings when applicable |
| Picker canceled | Caller unchanged | None required | Capture instead |
| Image undecodable | File-specific error | Replace image | Remove queue item |
| Model missing/corrupt | Engine unavailable | Repair/choose valid model | Return with source retained |
| No text | Empty recognition | Review crop/rotation | Retake or try again |
| Inference failure | Failed attempt | Retry explicitly | Review source |
| Cancel requested | Waiting for acknowledgment | Keep responsive | No duplicate cancel |
| History read failed | Existing list + error | Retry read | Keep current result |
| History save failed | Usable result + save warning | Retry save | Copy/export immediately |
| Clipboard unavailable | Selectable full text | Manual copy | Export TXT |
| Export write failed | Export failure | Choose destination again | Copy/share |
| No search matches | Query-specific empty state | Clear query | Change source filter |
| No table | Table-specific empty state | Open Text | Inspect Image |

## 12. Interaction verification checklist

1. Capture → Review → rotate/crop → Recognize → Result; repeat taps create one job only.
2. Gallery cancellation preserves caller; single image opens Review; multi-select stages Waiting items.
3. Cancel during each stage reaches Canceled, retains review, and never publishes a stale result.
4. Failure and no-text states retain the source and can retry with a new attempt.
5. Result opened from History matches that record; Back restores the same filter and scroll.
6. Region copy uses original block; correction changes Copy all/TXT but not original polygons.
7. Dirty editor exit protects text; theme and language changes retain the exact draft.
8. Table-less result displays no unrelated table. Export text/JSON reflects the active result.
9. Batch Start dispatches one item; Pause drains the current item; Resume continues remaining work.
10. Retry/remove/add update counters correctly; navigating to a result does not interrupt the queue.
11. History policy off prevents future auto-save without deleting old records; clear-all needs confirmation.
12. History read failure preserves records; Retry does not erase them.
13. All paths support Paper/Graphite and every shipped interface locale; source text remains unchanged.
14. Sheets trap focus, Escape closes the top surface, feedback is announced, and reduced motion is respected.

Record actual browser results separately. Camera permissions, image transformations, Room transactions, process death, native inference cancellation, Android clipboard/export, font scaling, and TalkBack require device validation.

### Recorded browser verification

The walkthrough passed 37 assertions across four bounded checks:

- 15 assertions: camera-to-review flow, rotation/crop preview state, duplicate-submission guard, successful completion, result Back behavior, no-table outcome, correction isolation, draft preservation across theme/locale changes, dirty-exit protection, cancellation acknowledgment, stale-completion suppression, and no-text recovery.
- 9 assertions: pause-after-current, no-save policy snapshot, queue navigation retention, item-specific failure, explicit retry staging, retry completion, correct result identity, and return to the queue.
- 11 assertions: history failure/recovery, actual-content search, record identity, confirmed deletion, session-only retained result, confirmed clear excluding queue resources, denied camera fallback, full-text clipboard fallback, and the layout matrix.
- 2 assertions: TXT payload uses the manual correction, while JSON retains original blocks plus correction and excludes a private source URI.

The layout matrix covered nine routes × two themes × two explicit locales (36 combinations), with no horizontal phone/content overflow or unresolved `undefined` labels at the observed browser viewport. Both string dictionaries contained the same keys.

Export validation inspected generated Blob payloads with the download click intercepted; it did not verify filesystem completion or Android document-provider writes. Clipboard verification forced the fallback path. Timer tests exercise the JavaScript simulation, not native inference interruption. Process death, OS permissions, background execution, real crop geometry, and native accessibility remain unverified.
