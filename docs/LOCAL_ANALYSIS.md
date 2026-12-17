# Local facial analysis

## Implemented pipeline

Photo Picker grants selected-image access. ImageDecoder applies orientation and bounds decode to a 1536-pixel maximum axis (reject sources above 120 megapixels). No cloud request occurs. A separate bitmap belongs to MediaPipe because MPImage.close() recycles it; Compose retains its own preview.

Bundled Google Face Landmarker float16/v1 detects up to two faces and supplies surface landmarks/expression blendshapes. Model source, Apache-2.0 license and SHA live in `app/src/main/assets/models/NOTICE.md`. These are existing pretrained weights, not Aesthory training. Only image-space x/y are used; model z is not interpreted as skeletal depth.

Capture gates require exactly one face, finite required points, image at least 512×512, points in frame, sufficient face/eye span, roll at most 8°, coarse pose skew at most 0.15 and expression score at most 0.35. These are initial engineering heuristics, not calibrated pose or clinical thresholds. No validated blur, lighting, skin-condition or occlusion classifier exists yet. Collapsed jaw, inner-eye or lower-face landmarks are rejected before plan generation. Rejections name the specific failed measurement condition and explain its effect, with routes to keep the photo or use coaching guides.

## Measurements

Convert coordinates to pixels before distances/angles to preserve image aspect ratio. Measurements describe a photograph's surface projection; perspective, lens, expression, landmark error and framing affect them.

| UI value | MediaPipe indices / calculation |
| --- | --- |
| Face width / height | distance(234,454) / distance(10,152); not classic clinical fWHR |
| Jaw contour / cheek width | distance(172,397) / distance(234,454); not bony gonial width |
| Inner / outer eye span | distance(133,362) / distance(33,263) |
| Lower-face share | distance(2,152) / distance(10,152); not hairline-based facial thirds |
| Image-left/right eye-corner slope | inner-to-outer angle relative to eye-center axis, sorted by image x; not clinical canthal tilt |

No objective PSL score, hidden-bone dimensions, maxillary projection, skeletal diagnosis or surgical plan is generated. Built-in style reviews combine the measured outline, a chosen effect, available styling options (hair, existing glasses, facial hair), and tone. Descriptive comparisons against the same face choose a reversible contrast experiment; these are engineering rules, not ideal-ratio cutoffs or learned judgments. Explicit goals override the default direction, with a warning when they emphasize an existing width/height effect. Each priority includes the observed rationale, a specific experiment and an action to skip. No selected tools produces a valid no-change plan. Reports distinguish measurements from preference-based styling. Generated drafts cannot replace measured facts.

## Optional Groq review

Local measurements and authored rules work without a key. Only Send once shares the displayed image as a newly encoded JPEG, measured estimates, goal, styling options and tone with Groq. The preview model must be available. No text fallback is permitted. Replies stay temporary unless saved in a report. Offline language model import and generation were removed in 0.10.0. Previously imported private files are left untouched.

## Style-review verification (2026-11-07)

Pure-rule tests cover changing geometry/goals, the goal tradeoff, selected-tool exclusions, empty selections, tone preserving facts, all 40 goal/tool combinations, invalid values and collapsed landmarks. Emulator photo checks use public test portraits, kept outside Git: the [MediaPipe sample](https://storage.googleapis.com/mediapipe-assets/portrait.jpg) exercises strong-expression rejection; a [public-domain Supreme Court portrait](https://commons.wikimedia.org/wiki/File:Ruth_Bader_Ginsburg_2016_portrait.jpg) exercises the successful report and changing goals without reinference. These checks prove paths and rendering, not population accuracy or styling efficacy.

The first photo action is above preferences. After analysis, preferences collapse behind an explicit adjustment control; the measured report stays available. Goal changes reuse the measured result. Tool/tone selections and optional drafts share ViewModel lifetime so returning from another tab does not silently relabel an old draft. Save style report writes a dated private note with measurements, priorities and any current Groq answer. The journal photo is saved separately.

## Style review 0.15

Two optional contour spans use the eye-axis projection of 54–284 and 176–400 relative to cheek and jaw spans respectively. Out-of-frame, collapsed and implausible pairs are omitted. These are 2D styling cues. The 0.85 upper-width, 0.55 chin-width, 0.40 lower-share and 4-degree eye-line differences are heuristic switches without clinical or population calibration.

The chosen effect, available tools and hair setup rank reversible trials. New report IDs end in an allowlisted move or BASELINE. The saved report keeps its private observations. Only the move title, public step and review question enter the shareable routine. Legacy reports retain the generic trial. Groq receives the proposed step and relevant hair constraint only after confirmation.

## Two-view review 0.16

The user selects two front views of themselves. No identity check is performed. Reject identical decoded images or identical metric sets. Different crops can pass. Discard the second bitmap after measurement. Compare shared spans within five percentage points and sorted eye slopes within four degrees to tolerate mirroring. These are uncalibrated agreement checks. Suppress automatic trials when recommendations or outline directions conflict. Saved reviews include comparison text.

Private trial preferences use one trial: reference per move. Keep prioritizes an available move, Adjust suggests a smaller test, Drop excludes the move. Reset archives the preference. Free-text notes do not set preferences. Groq sees only the independent first-photo request. No second bitmap or preference is added to its prompt.
