# Zayi Keyboard — REA spec

Source evidence: Threads post by firerock31 (2026-12-08) about
FLKB, a Japanese keyboard app. Video frames described: curved
QWERTY, split angled halves, one-hand kana flick grid.
Method: reverse-engineer the concept from post/video evidence.
Own implementation. No FLKB code, assets, or branding copied.

## Observed concept
- Ergonomic software keyboard follows natural hand position.
- Curved/arched rows bend toward the thumbs.
- Split layout: centre gap, halves angled to each thumb.
- One-hand compact mode shifted toward one thumb.
- Flick input for kana; conversion candidates beside keys.

## Zayi implementation
Modes (toggle in keyboard toolbar + settings):
1. Normal — straight rows.
2. Curved — rows arc down at centre, keys tilt to thumbs.
3. Split — left/right halves with centre gap, angled.
4. One-hand left / right — compact board shifted to thumb.

Keys: QWERTY EN+ID (same letters), number row toggle,
symbols pages, emoji panel, shift/caps (double tap),
long-press accents and symbols, key repeat on delete,
swipe left on delete/space area deletes word, space swipe
moves cursor.

Learning (Zen order): on-device personal dictionary.
- Learns words and next-word pairs from typed text.
- Suggestion strip: current-word completions + next-word
  prediction after space.
- Autocorrect common typos, tap suggestion to undo.
- Learned words screen: view, delete one, clear all.
- Toggle learning on/off. Password fields never learn.
  Incognito fields (no-personalized-learning flag) never learn.
- All data local only. No cloud. Export/import dictionary file.

Settings plain language: mode, number row, haptics, key
height, learning, autocorrect, suggestions, learned words,
update check with red dot and changelog.

Privacy: typed text never leaves device. No analytics.
Internet permission only for update check/download.
