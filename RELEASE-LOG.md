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
