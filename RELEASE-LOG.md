# Release log

## 1.0.0 — 2026-12-08

First release. Ergonomic IME: curved/split/one-hand/normal
modes, on-device learning dictionary with next-word
prediction, autocorrect with undo, optional encrypted
server sync (default off, bridge in server/), updater.

## 1.0.1 — 2026-12-08

Contrast fix: dark-mode headings were black on dark cards
(default content colour, no Surface wrapper). Light+dark
house tokens follow system night mode, explicit text colours,
keyboard palette follows night mode, pressed-key label uses
on-accent colour. All text pairs measured >=4.5:1 WCAG,
borders >=3:1. Rendered proofs proofs/v101/ (16 screens,
360px light+dark: settings, curved/split/left/right/normal,
symbols, emoji, suggestion strip). Tests+lint pass PC,
signed, secret scan 39 files clean.

## 1.1.0 — 2026-12-08
REA SwiftKey 9.13.21.4 + Gboard 18.6.8 APK bundles
(REA-REFERENCE.md). Glide typing, clipboard panel, voice
key, key preview/sound toggles, toolbar padding/no-clip,
split halves normal key size centre gap empty, one-hand
78% anchored + expand arrow + gentle curve. Proofs
proofs/v110 light/dark. Commit f783d41, release digest
sha256 4ddd1c7b matches local + desktop copy.

## 1.1.1 — 2026-12-08

True split: independent halves at edges, empty centre gap,
shear + key rotation to thumbs, split space per half.
Three variants from SwiftKey evidence: Thumb (24% gap, 7°),
Docked (30%, 0°), Numpad (32%, 4°, centre number pad).
Toolbar picker row + Settings picker. Proofs proofs/v111
360dp + tablet, light/dark, each variant. Tests+lint pass
PC, signed, secret scan clean.

## 1.1.2 — 2026-12-08

Toolbar overlap fix: reserved toolbar band (102dp) + arc
headroom, toolbar chips dip with the key arc, suggestion
chips 112x48dp at 360dp with 6dp separators, best candidate
centre + highlighted, mode/language in control row below.
Pure geometry in Logic.kt, unit tests assert zero chip/key
overlap all modes/variants. Proofs proofs/v112 (18 images,
measured table). Split style cycles from toolbar chip.

## 1.1.3 — 2026-12-08

True curved toolbar: chips sit on same arc as top key row
(dip 19.2dp curved = 0.40 x 48dp key arc), rotated to arc
tangent (suggestions +8/0/-8 deg at 360dp), split toolbar
follows split shear/half angles, centre chip flat. Zero
rotated overlap (SAT) all modes, suggestion chips 112x48dp.
Proofs proofs/v113 arc-overlay measured table. Tests+lint
pass PC, signed same key, secret scan 40 files clean.

## 1.1.4 — 2026-12-08

Realme real-device defect fixes: split rows reweighted so
each half totals half the row (g/v/space never cross into
centre gap), splitMapX clamp, numpad pad inset 7dp inside
gap — pad/key overlaps 0. One-hand toolbar+suggestions
constrained to 78% compact span anchored side. Empty
suggestion chip hidden under 3 candidates. Proofs
proofs/v114. Tests+lint pass PC, signed same key, secret
scan 40 files clean.

## 1.1.5 — 2026-12-08

Suggestions in empty arc space (Zen photo feedback): chips
inset into arc bowl, centre lowest highlighted, controls
compact at edges, curved pre-key 162dp -> 112.4dp. Split
dips to centre gap, one-hand inside compact span. Compact
layout spec: 3 letter rows + 1 bottom row (space, ?123
symbol shortcut, emoji), no number row by default (toggle
in settings off default, numbers via long-press/?123).
Proofs proofs/v115. Tests+lint pass PC, signed same key,
secret scan 40 files clean.
