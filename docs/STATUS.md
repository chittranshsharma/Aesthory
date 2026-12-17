# Status

2026-12-17 · Aesthory 0.16.0 · Android only · target phone 8 GB+ RAM; exact hardware unknown.

## Done

- Aesthory Intelligence compares two frontal views locally. Saved reviews accept Keep, Adjust, Drop and reset per styling step. Conflicting automatic directions pause the trial. Groq still evaluates only the first photo independently.

- Aesthory Intelligence adds optional upper and lower contour spans, four hair setups and reversible styling trials. Save a verdict to start its specific action in Today and revisit it on day seven. Groq photo reviews use the selected constraints and proposed step with per-request consent.

- You → Body trends supports dated check-ins, eight charts and reading lists. Coach shows local first/last readings for the current comparison period. My progress photos offers quick matching, side-by-side or single views and exact-date body measurements. Changing device zones can shift measurement dates.

- Coach → Compare progress compares adjacent 7/28-day windows per routine, including logged time and linked experiment notes. Rates use each local day’s final version and pause/archive state from upgrade onward. Earlier check-ins remain visible with unknown schedule coverage. Archived routines, full-day streaks and recurring weekday gaps appear in comparisons. Optional editable Groq drafts use aggregates, goals and preferred tone.

- Coach saves private chats and style reports without the source photo. Opt in to reuse one same-topic exchange per Groq follow-up. Build a 30/60/90-day plan from goals and available minutes, or try a report suggestion for seven days in Today and record dated observations.

- Groq is the only generative provider. Five coaching topics and opt-in vision requests use a personal key, check model access and reject incomplete replies. No image fallback. Removed LiteRT-LM and model import. Older private model copies are untouched.

- Today has full-row check-ins, animated completion and undo. Routines groups editable actions. You groups progress, movement and tools. Coach → Get my style review ranks reversible changes using the measured outline, selected goal and available styling options. Adjust preferences without another scan. See LOCAL_ANALYSIS.md.

- Daily steps: You → Daily steps requests read-only Health Connect access, displays seven local-calendar days with freshness and contributing apps, and refreshes on screen resume or tap. Unfiltered platform aggregates handle overlapping activity sources. Each read replaces the in-memory view, including lower/deleted totals. Missing data, unavailable/update states, denied/revoked access and local privacy explanation are covered. See HEALTH_CONNECT.md.

- Nutrition: You → Nutrition reads screenshots with bundled local OCR, offers editable date/calories/macros, and requires explicit save. Manual entry, daily replacement, persistent duplicate-image receipts and encrypted recovery work offline. Images/OCR text are not retained. See NUTRITION.md.
- Hevy: You → Workouts reads bounded CSV files locally, previews new/unchanged/changed sessions with source units and a reviewable time zone, and shows exercise/set history. Reimports skip unchanged workouts; corrections require explicit whole-workout replacement. Revision checks and transactions prevent stale or partial saves. See WORKOUTS.md.
- Room schema 8 and backup payload 8 include schedule history and read payloads 2–7. Workouts and sets join explicit encrypted backups; source CSV files are not retained. History screens now correctly explain that older records remain on the phone, not automatically backed up.
- Existing detailed habits, products/references, weekly targets/review, timers/reminders, private progress photos, routine sharing and built-in coaching remain available.

## Verified

- API 35 verified Adjust in a later review, duplicate and failed captures, and eight matching checks on a reframed public portrait in light/dark with 1.3× text. Independent repeat photos and authenticated Groq vision remain unverified.
- API 35 public portrait verified changing the verdict without rescanning, new spans, report saving across theme changes, 1.3× text and a specific action in Today. Authenticated Groq vision and recommendation accuracy across people remain unverified.
- API 35 upgrade checked logging and chart refresh, matching pair and single views, light/dark and 1.3× text. Unit tests cover corrections, DST, exact-date matching and excluded photos.
- Verified schedule edits, pause/resume, archives, backup round trips, legacy baselines, streaks and weekday patterns. API 35 in-place upgrade retained routines and linked observations in light/dark and enlarged text.
- Verified comparison dates, undo, missing schedules and draft privacy. API 35 showed 7/28-day views and a linked follow-up in light/dark with enlarged text. Live Groq review remains unverified.
- API 35 light/dark and enlarged text checks covered starting a plan, reopening a saved report after restart, starting an experiment and saving a dated follow-up. Tests cover context isolation, scheduling, duplicate starts, persistence and export privacy.
- Groq request and response tests passed. On API 35 checked invalid-key rejection, removal, specialist UI, photo confirmation and cancellation, light/dark and enlarged text. Unauthenticated endpoint probes returned 401. No valid key was available.

- Checked count completion and undo, routine creation dialog and action details, grouped navigation, light/dark and 1.3× text on API 35. Public portraits exercised expression rejection and a successful review. Selecting softer styling and existing glasses moved frames first without another scan. Tests cover 40 goal/tool combinations and collapsed landmarks. Style rules remain subjective and uncalibrated.

- **164 unit tests passed**, zero failures/errors. Added CSV quoting/newlines, decimal and unit/date variants, invalid/partial files, DST ambiguity, duplicate/replacement, stale-preview, rollback, original-v6 migration and backup integrity/overflow checks.
- **8 Android tests passed** on the owned API35 emulator with Wi-Fi/mobile data disabled. Real bundled nutrition OCR, file-based workout parsing, corrected totals/sets after database reopening, duplicate protection and encrypted recovery passed alongside timer/photo/library checks.
- Debug/test APK builds and lint passed: **0 errors, 26 warnings**; no suppressions.
- Manual UI: selected CSV through Android Files, reviewed two workouts, saved, compared old 60 kg versus imported 65 kg, explicitly replaced one while skipping the other, then reimported with 0 new/0 changed/2 already saved. Reopened exercise history showed the corrected sets. Light/dark and 1.3× text checked; final wording reviewed. Nutrition's saved day remains intact after the upgrade. Generated fixtures/captures stay ignored.
- Steps checks cover direct aggregate forwarding, decreasing refresh totals, missing versus zero, unavailable/denied/revoked access, permission loss during a read and DST day boundaries. The real API35 provider permission flow was denied, granted and revoked/reconnected. Offline framework reads returned seven days. Light/dark and enlarged text were inspected, including the local privacy screen.
- These are emulator/generated-fixture checks, not physical-phone performance measurements or universal export/layout coverage. Full TalkBack/domain review remains pending.

## Next

- Validate repeatability across independently captured portraits and verify authenticated Groq vision. Secondary feature work is paused.

Limits: nutrition recognizes conservative English labels. Hevy accepts English/ISO local dates and one time zone per file; ambiguous/repeated exercise-set identities are rejected. Health Connect steps show a live seven-day view held in memory, outside backups. Actual Fitbit/watch overlap and older-provider hardware remain unverified. Live Notion integration is pending. Authenticated Groq generation remains unverified. Timer alerts remain subject to Android delivery restrictions.

## Checks

JDK 21; SDK37; pinned dependencies. Use the checked-in wrapper:

```powershell
$env:JAVA_HOME = Join-Path $env:USERPROFILE '.cache\ritloom\jdk-21.0.13+9'
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug :app:lintDebug
# Connected tests uninstall the app: use only an owned test emulator.
.\gradlew.bat :app:connectedDebugAndroidTest
```

Reports: `app/build/reports/`; APK: `app/build/outputs/apk/debug/app-debug.apk`. Feature contracts: HEALTH_CONNECT.md, WORKOUTS.md, NUTRITION.md, WEEKLY.md, TIMING.md, HABITS.md, BACKUPS.md.
