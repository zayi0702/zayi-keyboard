# Zayi Keyboard — REA reference: Gboard and SwiftKey

Date: 2026-12-08. Zen order: refine Zayi Keyboard.
Method: direct APK inspection. The `rea` CLI was not on PATH.
No code, assets, dictionaries, or branding were copied.
Only package facts, file inventories, resource names, and
short user-facing strings were sampled.

## Evidence grades

- **Measured** — read from the APK file, manifest, inventory,
  resource string pool, or Zayi source in this session.
- **Unmeasured** — inferred structure or behaviour. It was not
  run on a device. A string in an APK does not prove the
  feature is on for every device, account, or country.

Limits (Measured): both apps are split-APK bundles (`.apk+`),
not single APKs. Both dex sets are heavily obfuscated, so
class-name sampling gives almost no feature signal. Gboard
resource file names are also obfuscated. SwiftKey resource
names stay readable. String counts are not comparable:
SwiftKey base holds 5,696 strings (English is a split),
Gboard base holds 221,184 strings (many languages in base).

## 1. Per-app facts (Measured)

### Microsoft SwiftKey Keyboard

- File: `Microsoft_SwiftKey_Keyboard_9.13.21.4_102_gisy.apk+`,
  20,232,824 bytes.
- Package `com.touchtype.swiftkey`, version `9.13.21.4`,
  versionCode 1236598848, minSdk 26, targetSdk 36.
- Splits: `base.apk` 26.6 MB, `split_config.arm64_v8a.apk`
  10.8 MB, `split_config.en.apk`, `split_config.xxxhdpi.apk`.
- Base: 4,362 entries. Two dex files, 9.16 MB + 8.09 MB.
  `res/` 2,671 files (293 layouts). `assets/` 1,493 files:
  themes 1,275 in 11 theme folders, cards 115, appconfig 48.
  711 `keyboard_layout_*.json` raw files (many languages,
  compact and PC variants). IME service:
  `com.touchtype.KeyboardService`. 49 activities, 26 services.
- Native (arm64 split): `libfluency-java-internal.so` 5.1 MB,
  `libonnxruntime.so` 3.7 MB, `libhwr_jni.so` (handwriting),
  `libsigner.so`. Prediction and handwriting run in native
  code with an on-device ML runtime.
- Permissions: INTERNET, ACCESS_NETWORK_STATE, ACCESS_WIFI_STATE,
  VIBRATE, WAKE_LOCK, RECEIVE_BOOT_COMPLETED, POST_NOTIFICATIONS,
  RECORD_AUDIO, CAMERA, NFC, HIGH_SAMPLING_RATE_SENSORS,
  READ_MEDIA_IMAGES, READ_MEDIA_VISUAL_USER_SELECTED,
  READ/WRITE_EXTERNAL_STORAGE (legacy), INTERACT_ACROSS_PROFILES,
  AD_ID, install-referrer, push (C2DM), plus own
  language/config provider permissions.

### Gboard

- File: `Gboard_18.6.8.1002251336-release-arm64-v8a_103_chvc.apk+`,
  68,056,376 bytes.
- Package `com.google.android.inputmethod.latin`, version
  `18.6.8.1002251336-release-arm64-v8a`, versionCode 176072046,
  minSdk 32, targetSdk 37.
- Splits: `base.apk` 87.7 MB, `split_brella_feature_split.apk`
  35.6 MB (one file: `libtensorflow_jni.so` 35.5 MB),
  `split_tenoranimation_feature_split.apk` 6.3 MB
  (`libtenoranimation_jni.so`), `split_config.xxxhdpi.apk`.
- Base: 9,046 entries. Four dex files, about 20.4 MB total.
  `res/` 8,876 files, names obfuscated. `assets/` 141 files:
  theme style sheets 123. `resources.arsc` 18.6 MB.
  IME service: `com.android.inputmethod.latin.LatinIME`.
  29 activities, 22 services, 9 providers. Also a system
  spell-checker service and a clipboard content provider.
- Native (base, 14 libs): `libintegrated_shared_object.so`
  34.0 MB, `libgrammar-checker_jni.so`, three `libscam_*.so`,
  `libexpressive_concepts_model_less_predictor_jni_native.so`,
  `libogg_opus_encoder.so` (voice), image processing libs.
- Permissions: INTERNET, ACCESS_NETWORK_STATE, ACCESS_WIFI_STATE,
  VIBRATE, WAKE_LOCK, RECEIVE_BOOT_COMPLETED, RECORD_AUDIO,
  CAMERA, READ_MEDIA_IMAGES, READ_MEDIA_VISUAL_USER_SELECTED,
  READ_CONTACTS, GET_ACCOUNTS, READ/WRITE_USER_DICTIONARY,
  FOREGROUND_SERVICE, INTERACT_ACROSS_PROFILES, GET_PACKAGE_SIZE,
  INJECT_KEY_EVENTS, AICore bind, personal-context permissions,
  READ_EXTERNAL_STORAGE (legacy, maxSdk 32).

Reading: both rivals are 20–68 MB bundles with native ML.
Zayi at about 7.5 MB cannot and should not match that mass.
The useful lesson is interaction structure, not model size.

## 2. Feature inventory with evidence (Measured strings)

### SwiftKey

- Glide: called Flow. "Flow type by sliding between the keys",
  "Show predictions after Flow", gesture space/prediction
  options. No "glide" string in base.
- Clipboard: pin items so they do not expire after 1 hour,
  slide to delete, images as well as text, typed shortcuts
  that expand to clips, cloud clipboard with Windows devices,
  quick-paste chip on the prediction bar.
- GIF/sticker/emoji: GIF tabs with recents; provider configs
  name GIPHY, Klipy, Tenor. Dynamic stickers, sticker gallery,
  emoticons, emoji predictions, emoji font choice, camera
  photo/video stickers.
- Translate: Microsoft Translator. Text is sent to Microsoft.
  Offline only through the separate Translator app.
- Voice: voice typing layout and microphone view, AI voice
  onboarding. RECORD_AUDIO permission.
- AI/search: Copilot and Bing entry points, AI search answers,
  rewrites ("Type at least three words"), tone panel,
  grammar/spelling/punctuation suggestions in prediction bar.
- Modes: one-handed mode, floating mode with drag paddle,
  resize with horizontal/vertical handles, mode switcher icons.
  No split-keyboard string for phones (split hits are UI
  library noise and test activities).
- Themes: theme store assets, custom theme designer, photo
  background editor, key borders, long-press symbols can be
  shown on keys if the theme supports it.
- Typing: autocorrect toggle, undo autocorrect on backspace,
  remove a prediction, personal dictionary backup and sync
  (OneDrive, Microsoft account), number row options,
  long-press duration, key pop-ups, keypress sound profiles,
  vibration, double-tap space for period, spacebar tap inserts
  middle prediction, hold/slide spacebar moves cursor,
  swipe on period key for punctuation, quick-delete ribbon.
- Layouts: QWERTY, Dvorak, Colemak, AZERTY and many language
  layouts, each in standard/compact/PC forms; swipe spacebar
  to change layout; left/right numpad; handwriting layouts
  (Chinese character sets in raw files).
- Privacy: incognito mode toggle (theme change blocked in
  incognito), privacy home screen, consent screens.
- Settings: searchable settings; navigation graphs for typing,
  layout and keys, sound and vibration, rich input, emoji,
  themes, account, cross-profile sync. Dedicated activities
  for languages, themes, custom themes, resize, clipboard,
  account. Toolbar is customisable: "Drag icons to reorder
  or add to the toolbar", collapse/expand toolbar.

### Gboard

- Glide: "Glide typing", glide trail, glide delete (glide
  left from Delete to delete words), auto-commit options.
- Clipboard: text and images kept 1 hour, pin with long press,
  edit clips, clipboard suggestions and paste chips.
- Text editing panel: select all, copy, cut, paste, undo,
  redo, cursor arrows. Undo/redo also as toolbar chips.
- GIF/sticker/emoji: Tenor GIF search (own feature split),
  Emoji Kitchen stickers, photo/custom stickers, emoticons,
  sticker predictions, emoji search.
- Translate: translate box; text is sent to Google.
- Voice: Assistant voice typing, SmartEdit voice commands,
  voice proofread ("say Fix it"), voice disabled in incognito.
  Opus encoder lib and RECORD_AUDIO.
- AI/writing: proofread, grammar correction with underline,
  rewrite tones, Writing Tools, Smart Compose, spell checker
  service for the whole system.
- Modes: floating keyboard with saved position/size, resize
  from edges and corners, one-handed mode, split keyboard
  (tablet/foldable style sheets), landscape and tabletop
  rules, physical-keyboard layouts and shortcuts.
- Themes: 123 theme style sheets, theme builder and editor
  activities, key borders, popup on keypress, font size
  follows system.
- Typing: next-word prediction, emoji prediction, personal
  dictionary (add word, usage dictionary), contacts names for
  spell check, autocorrect levels, revert autocorrect,
  suggestion strip with access-point icons (default 5, or 6
  landscape; user can set 3–8 and reorder), number row and
  number row for passwords, long-press spacebar trackpad,
  swipe spacebar cursor, double-tap spacebar period,
  gesture delete, handwriting (full/half screen) and stylus.
- Camera: scan text with OCR, sign-to-text camera preview.
- Privacy/learning: incognito mode, personalization controls,
  federated learning ("Improve Gboard"), usage statistics
  toggle, metrics keys. Learning is opt-in machinery, not
  plain local-only.
- Settings: headers for language, preferences, theme, gesture,
  correction, dictionary, personal dictionary, clipboard,
  expression, translate, voice, stylus, physical keyboard,
  privacy, help and feedback, about. Settings search provider.

## 3. Inferred structure (Unmeasured, from evidence above)

- Layout: one letter board plus panels that replace it
  (emoji/GIF/sticker/clipboard/translate/voice/editing).
  Panels keep the same height as the board. Bottom row stays
  stable: symbols, emoji, comma, space, period, enter.
- Toolbar/suggestion strip: one strip does two jobs. Idle:
  tool icons. Typing: word candidates. Both apps let the user
  choose and reorder tool icons. Suggestion count is small
  (3 words is the norm; tools fill the rest when idle).
- Long-press: accents and symbols in a small popup above the
  key; slide to pick, release to commit. Optional hint labels
  on keys. Long-press duration is a setting.
- Glide: finger path over letters, visible trail, best word
  committed on lift, other candidates stay in the strip.
  Glide left from Delete deletes words. Space is auto-added
  after a glide word.
- Clipboard: history with 1-hour expiry, pin to keep, tap to
  paste, long-press or slide to delete, shortcuts/snippets in
  SwiftKey. Recent clip can appear as a paste chip.
- Voice: toolbar mic opens a voice panel in place. Gboard
  keeps the toolbar reachable during voice. SwiftKey uses a
  separate helper activity.
- Themes: preset colours plus custom photo themes. Light and
  dark variants per theme. Key borders and popups are toggles,
  not separate themes.
- Settings: grouped by task (typing, layout, sound, themes,
  languages, privacy), searchable, plain names. Deep settings
  exist but the first screen stays short.

## 4. Zayi today (Measured from source, v1.1.0 in progress)

Source already goes past the v1.0.1 changelog. Present:
curved/split/one-hand/normal modes, EN/ID language picker,
learning dictionary with next-word prediction, autocorrect
with undo, sync bridge (default off), emoji page, symbols
pages, number row, long-press accents with alt hint labels,
key preview popup, glide typing with trail and candidates,
clipboard page (12 clips, local, clear all), voice key via
system recogniser, haptics toggle, key sound toggle, key
height scale, space swipe cursor, delete swipe, light/dark
themes. Toolbar: mode, language, 3 suggestions, clipboard,
voice, settings, hide. Permissions stay minimal (VIBRATE,
internet for update/sync).

So the gap is not core typing. The gap is polish and a few
high-value panels: text editing, clipboard pin/expiry,
toolbar choice, resize, emoji search/recents, settings search
and grouping, and proof on device.

## 5. Parity table

Status: have / partial / missing. Plan is v1.1.0 scope.
"Skip" means a deliberate non-goal, with reason.

| Feature (Gboard/SwiftKey) | Zayi | v1.1.0 plan |
|---|---|---|
| Curved/split/one-hand/normal | have, ahead | Keep. Polish hit areas in split/curved. |
| Glide typing + trail | have | Add glide-delete word; auto-space after glide. |
| Suggestions + next-word | have | Keep 3. Long-press suggestion to remove word. |
| Autocorrect + undo | have | Also undo on backspace right after correction. |
| Learning dictionary | have | Show word count; export/import already in spec. |
| Dictionary sync/backup | have (own bridge) | Keep default off. Plain on/off + delete copy. |
| Clipboard history | partial | Pin, 1-hour expiry for unpinned, slide/long-press delete, paste chip for fresh clip. |
| Clipboard shortcuts/snippets | missing | Add pinned clip shortcut word (local only). |
| Text editing panel | missing | Add panel: arrows, select, copy, cut, paste, undo, redo. |
| Voice typing | partial | Keep system recogniser. Show listening state in toolbar; hide in password/incognito fields. |
| Emoji panel | partial | Recents row, categories, search by name (EN/ID). |
| GIF search | missing | Skip: needs cloud service and tracking. |
| Stickers / Emoji Kitchen | missing | Skip: cloud assets, large size. |
| Translate panel | missing | Skip cloud. Revisit only with on-device model. |
| AI rewrite/proofread/Copilot | missing | Skip: cloud text sending breaks privacy rule. |
| Web search in keyboard | missing | Skip: same privacy reason. |
| Floating keyboard | missing | Add if cheap: drag paddle + saved position. Else v1.2. |
| Resize keyboard | partial (key height) | Drag top edge to resize; save per mode. |
| One-hand left/right | have | Add quick switch side from toolbar long-press. |
| Split for tablet/foldable | partial | Split mode exists. Test landscape widths. |
| Themes | partial (light/dark) | Add 4–6 colour presets + key borders toggle. No photo themes, no store. |
| Key popups / preview | have | Toggle already; check curved-mode position. |
| Long-press accents/symbols | have | Add long-press duration setting; symbols on letter keys optional. |
| Number row | have | Add number row in password fields always. |
| Layouts Dvorak/Colemak/AZERTY | missing | Skip v1.1. QWERTY EN/ID is the product. |
| Many languages | missing | Skip. EN/ID done well beats 100 done badly. |
| Handwriting / stylus | missing | Skip: native model cost, low use for Zen. |
| Scan text / camera | missing | Skip: camera permission cost. |
| Incognito mode | partial | No-learn flags honoured. Add visible incognito state + manual toggle. |
| Haptics / key sound | have | Add strength choice (off/light/strong). |
| Toolbar customise/reorder | missing | Let user pick 2 extra tools (edit, emoji, clipboard, voice). Keep strip simple. |
| Settings search/groups | partial | Group settings; add search only if list grows. |
| Spell-checker service | missing | Skip: system role, low value. |
| Physical keyboard | missing | Skip. |
| Account, ads, rewards | missing | Never. Privacy and size. |

## 6. Priority refinement list for v1.1.0

P0 — daily typing feel (do first):
1. Text editing panel with arrows, select, copy, cut, paste,
   undo, redo. Both rivals have it; Zayi users must leave the
   keyboard to fix text today.
2. Clipboard pin + 1-hour expiry + delete one clip + fresh
   paste chip. Matches both rivals' proven rule.
3. Glide-delete word and auto-space after glide word.
4. Long-press a suggestion to forget that word. Undo
   autocorrect with backspace. Small, high trust.
5. Emoji recents + categories + EN/ID search.
6. Visible incognito/no-learn state in toolbar. Voice key
   hidden in password fields.

P1 — fit and finish:
7. Resize by dragging top edge; save height per mode.
8. Colour presets (4–6) + key borders toggle, light/dark safe.
9. Toolbar tool choice (pick 2 extra tools, reorder not needed).
10. Haptic strength, long-press duration, sound profile choice.
11. Pinned-clip shortcut words (type shortcut, tap chip to paste).
12. Settings grouped by task with plain names; keep one screen
    for the common toggles.

P2 — only if P0/P1 proof is clean:
13. Floating mode with drag paddle and saved position.
14. Landscape/tablet split width rules.

Non-goals (state in changelog): no GIF/sticker cloud, no
translate cloud, no AI rewrite, no web search, no account,
no ads, no handwriting, no extra languages. Reason in one
line: typed text stays on the device.

## 7. Proof checklist before calling v1.1.0 done

- Device proof still open from v1.0.0 queue: install, enable
  IME, type in a real app. No parity item counts without it.
- Test each mode at 360 px and landscape. Check toolbar does
  not crowd suggestions.
- Password field: no learning, no suggestions, no voice,
  number row on.
- Clipboard: copy, pin, wait/expiry logic, paste, delete,
  clear. Clips never sync.
- Glide word, glide-delete, autocorrect undo both ways.
- Contrast at least 4.5:1 in every new preset, light and dark.
