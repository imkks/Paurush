# Men's Health (Kotlin)

Native Android redesign of the owner's Kegel Men app: offline-first pelvic-health
trainer, no paywall, no account, no community, no AI chat, no analytics.
Design: Aurora glass (Stitch "Men's Health — Glass", Aurora Today V2 + Living
Orb Player V2 adopted). Habit layer: anchor cue → tiny session → immediate
specific reward → visible proof → identity.

## Assumptions (rename freely)

- App name **Men's Health**, package **`com.imkks.menshealth`**
- minSdk 26, target/compile 36, dark Aurora glass default, system sans
  (Inter not bundled: no local license file; Stitch used Inter, swap later)
- Local only. No GitHub remote/push yet.
- Haze backdrop blur **not** used: static translucent glass over static aurora
  gradients (intentional fallback, zero scrolling-list blur cost). Revisit if
  on-device look needs live blur on hero/nav only.
- Voice cues are bundled (see enrichment pass below); tones remain only
  as the fallback if a cue asset fails. VIBRATION/SILENT never play audio.

## Build

```bash
./run-gradle.sh :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

`run-gradle.sh` wraps the VM toolchain (JDK 17 + SDK 36 in
`~/workspace/toolchains`), an isolated `.gradle-home`, and a truststore
regenerated from the current egress CA (the shared one goes stale on CA
rotation and breaks dependency downloads with PKIX errors).

## Architecture

Single activity, Compose Material3, Navigation Compose.
`domain/` pure logic (plan engine, streak/freeze, player phases — unit
tested), `data/` Room + DataStore repository, `content/` seed + manifest,
`reminders/` local AlarmManager notifications, `ui/` Aurora theme/components
and stateless screens wired in `ui/AppNav.kt`.

## Enrichment pass (2026-12-26)

Governed by the product enrichment feature doc
(`~/workspace/your_files/Paurush-Product-Enrichment-Feature-Doc.md`):
bundled sensory value first, downloads only as enrichment, honest
claims unchanged.

- **Design system**: Aurora tokens (ink-navy ramp, glass depth layers,
  hairlines, radii/spacing/motion scales in `ui/theme/Theme.kt`),
  richer components (`ui/components/DesignComponents.kt`, `Motion.kt`,
  `ui/screens/Elevation.kt`) and elevated screens across Today/Train,
  player, library, progress, calculators, downloads, onboarding and
  system. Dark Aurora is the finished theme.
- **Bundled media**: 113 files, **4.58 MiB** under
  `app/src/main/assets/media/` (voice/tick cues, breathing gongs,
  find-muscle/story/exercise videos, podcast + article covers),
  transcoded from the owner's own Kegel Men resources by
  `tools/bundle_media.py`; full inventory/provenance in
  `docs/assets-inventory.md`. Podcast audio and fitness loop videos
  stay manifest downloads (Cloudflare switch-on below).
- **Voice cues**: audible cue mode (`CueMode.TONES`) plays the bundled
  voice cues (get-ready / squeeze / relax / complete / flick / tick,
  spoken counts 1–20 API) via `session/SessionCues.kt`, falling back
  to tone beeps only if an asset fails. The breathing player loops the
  pattern's bundled gong track in audible mode (pause/resume in place,
  stops on finish/leave; box breathing has no original gong and stays
  silent). Confirm cue wording on-device before release (identified by
  filename/call sites, not transcription — see inventory notes).
- **Covers + video in UI**: library rows, podcast detail, article
  reader and podcast player show the real bundled WebP covers
  (`ui/components/BundledCover.kt`, IO decode + LRU cache, aurora
  gradient/monogram fallback for guides or missing assets). The
  find-your-muscle guide embeds the bundled pelvic-floor animation
  (muted loop from the asset descriptor, orb fallback on failure).
- **Deferred, deliberately**: Inter typeface (no licence file bundled;
  system sans until Inter ships with its OFL licence), Haze live
  backdrop blur (static translucent glass over aurora gradients;
  revisit for hero/nav only if on-device look demands it), and the
  light theme (Material scheme exists, screens still paint the dark
  Aurora palette).
- **Icons note**: `material-icons-extended` is now a dependency for
  full glyph coverage; release is currently unminified, so enable R8
  (`isMinifyEnabled`) before shipping or the extended set adds several
  MB to the release APK.

## What's real vs placeholder

Real: onboarding (goal/anchor/plan preview → first session), Today, Train,
level path, quick picker, Kegel player (phases, pause, end-early reasons,
haptic/tone/silent cues), breathing, session complete with real record
sentence + difficulty adaptation, pelvic test, find-muscle guide, body
program detail + fitness player shell, streak/freeze/rest logic, reminders
(anchor + one follow-up, discreet text, Start/60s/Rest actions, day mask,
quiet hours), and the full Stitch Batch 3 + 4 translation:

- **Library**: Listen/Read/Guides/Saved, search, category chips, curriculum
  paths with real listened/read progress, saved + resume persisted in Room,
  podcast detail, article reader with **real bundled bodies**
  (`assets/article_bodies.json`, 846 KB, 52 articles/305 sections/260 FAQs +
  8 guides, generated by `tools/generate_article_bodies.py`, URLs stripped),
  guide reader, reading progress persisted.
- **Podcast player + downloads**: Media3 ExoPlayer screen (scrub, ±15s,
  speed, sleep timer, next, resume position), `PlaybackService`
  (MediaSessionService) registered, download manager against the manifest
  contract (per-item/pack, pause/resume/cancel/delete, Range resume,
  sha256 verify when present, Wi-Fi-only gate, real storage meter).
  Background playback runs through MediaController + PlaybackService
  (leaving the player keeps audio, lock-screen controls, sleep timer and
  resume owned by the service). Downloads run in-process (no WorkManager):
  process death keeps the
  `.part` file + record and Resume continues.
- **Progress & system**: strength score + how-calculated, weekly minutes
  chart, streak calendar heatmap, badges, challenges (day-8 unlock,
  toggle check-in, leave/rejoin archives runs to history, advice/benefits
  from the original payload), knowledge check (F1-L1 group/level on
  attempts) with score history, weekly review, comeback (freeze/rest
  aware, dismissal persisted per break), biweekly goal check-in, full
  settings, reminder setup, backup export/import JSON (validate-first,
  round-trip tested, includes calculator results + archived challenge
  runs + comeback dismissal), Glance widget (standard + discreet
  variants, Start deep link, snapshot refreshed from AppNav).
  Light/system theme restyles Material components only — screens still
  paint the dark Aurora palette, so dark is the finished theme.

Placeholder: downloadable media only (podcast audio, fitness videos).
`assets/manifest.json` follows the plan §6 contract with placeholder
`baseUrl https://example.invalid/mens-health/v1/` and empty sha256.
While placeholder, download/stream attempts fail honestly in UI
("library server not configured") — nothing is locked, nothing faked.
Covers, voice cues, gongs and the find-muscle video are real and
bundled (enrichment pass above).

## Cloudflare switch-on

1. Upload media mirroring manifest paths to R2/CDN.
2. Regenerate `assets/manifest.json` with the real `baseUrl`, exact
   `sizeBytes` and `sha256` per item (seed sizes are catalogue
   approximations).
3. Rebuild; verify streaming, per-item + pack downloads, storage totals
   and sha256 verification on device. No code change needed.

## Must-have pass (2026-12-23)

1. **Level-up gate + celebration**: 10 completed sessions at level AND pelvic
   test (hold threshold for next level or +2s improvement); Level Path shows
   progress/reasons and an earned Level-up action; preview never sets level
   (explicit override switch only, preview sessions record at current level).
   No vanity points — strength score is the single summary number.
2. **Onboarding tunes the app**: goal orders daily tip + library curriculum
   paths; self-rating sets starting level (cap L3, gentled prescription);
   can-isolate=no/unconfirmed routes to find-muscle guide before Day 1.
3. **Notification permission** requested at the anchor step with rationale,
   graceful decline, exact-alarm settings path, Settings re-enable hint.
4. **Overtraining warning**: daily load cap by level (sessions/minutes,
   discomfort escalates to rest-suggested) + extra-beyond-plan warning dialog
   with Proceed / Rest today / Cancel. No medical claims.
5. **Screen-off Kegel session**: foreground `SessionService` (specialUse on
   Android 14+, Play Console declaration needed at submission; mediaPlayback
   mask only as pre-14 fallback) owns phase ticking/cues, discreet
   notification with Pause/End, call/focus interruption auto-pause with exact
   resume, time-bounded wake lock, service persists the record exactly once.
6. **Background podcast** via MediaController (above).
7. **Today composition**: active-challenge check-in card, continue
   listening/reading from real resume data (hidden when none), rotating
   breathing/test/knowledge suggestion; hero Start stays the one primary CTA.

## Logic-fix batch (2026-12-23, four lanes + integration)

- **Fitness/breathing/Today**: breathing is time-dosed (~2 min of whole
  cycles, six patterns incl. 4-7-8 / kegel 4-8 / alternate-nostril;
  Train chips preselect the pattern; ≥80% of dose = completed, earlier
  exit logs a partial with no streak credit). Body programs sequence
  every exercise at its real seed dose (reps, bilateral change-sides,
  hold pauses, transitions; ≥80% = completed BODY session). Today
  suggestion rotates breathing / body program / knowledge / pelvic test
  by eligibility (test only ≥7 days after the last, or when the level
  gate waits on it; nothing already done today), fed real history.
- **Calculators**: the original's 9 self-assessments recovered into
  `assets/calculators.json` (`tools/extract_calculators.py`), sum +
  matrix scoring on-device, disclaimer on list/intro/result, results
  persisted (Room `calculator_results`, answers kept) with last-result
  chips and score trend vs the previous run. Entry cards in Library
  and Progress. Self-assessment framing only — no diagnosis claims.
- **Freeze/progression/challenge/knowledge/comeback**: weekly free
  freeze from day one (use-it-or-lose-it) + banked freezes (1 per 7
  adherent days, max 2), single-miss-only auto-apply, rules shown in
  the open. Level gate needs 10 sessions over ≥5 distinct days + test;
  gentled onboarding dose (incl. age band 60+, reason shown) actually
  runs in the player; honest per-level duration copy everywhere
  ("about 1½ min" L1 … "about 6½ min" L5, no flat "~2 min"); pelvic
  test day earns streak credit and resets the retest reminder.
  Challenges: 80% completion bar, toggle check-in, archive-on-leave/
  rejoin, day-8 unlock, advice/benefits in seed. Comeback only when
  freeze/rest no longer cover the break and a real streak broke;
  dismissal persisted per break. Difficulty rating only after
  completed Kegel/quick sessions; Easy shows the real strength-score
  delta when it moved.
- **Player feel/tip/reset/reminders**: player cue/feel pass, tip
  read-state (Today marks read, quiet "Read ✓"), optional daily-tip /
  weekly-retest extra reminders (one extra slot/day max, tip/test
  notification actions route to Library / pelvic test), reset cancels
  in-flight downloads before deleting files and clears reminder/tip
  state. DB is version 3 (destructive fallback still on, pre-release).

Real vs placeholder after this batch: everything above is real and
on-device. Still placeholder then: downloadable media only (manifest
baseUrl/sha256, exercise/podcast video+audio); covers/cues/gongs/video
have since been bundled (enrichment pass above). Breathing
alternate-nostril timing (4s/4s) is our labelled choice where the
original was server-owned; calculator tier wording is the seed's
verbatim, shown as self-assessment.

## Next / deferred

1. Light-theme screen migration; Inter (with licence) and Haze blur
   remain deferred by choice (see enrichment pass).
2. On-device visual/UX check (session service, background audio, permission
   flow, calculators, fitness/breathing players) against Stitch screenshots.
3. Privacy/terms/help pages at publishing time (deliberately deferred).
4. Server/community/AI remain ruled out for now; real media later from
   the owner's Cloudflare (see switch-on steps above).
5. Small deferred wiring: player display mode still in its own
   SharedPreferences (not Profile); tip/retest reminder toggles live in
   the reminder prefs mirror (not Profile/DataStore); level-up
   celebration triggers from the level path only; downloads still
   in-process (no WorkManager); restart-plan keeps history and the
   level gate counts level-1 sessions all-time (no plan-start date).

Unslop audit + fix pass 2026-12-26: see Paurush-Unslop-Audit.md (your_files). Quiet glass, accent discipline, one primary/screen, 4dp grid, eyebrow/greeting removal. Lint re-run pending (daemon OOM under parallel load); tests 227/227, APK built.
