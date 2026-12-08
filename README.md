# Zayi Keyboard

Ergonomic Android keyboard. Curved, split, one-hand, and
normal modes. Learns words on device only; password fields
never learn; no cloud upload.

Build: `./gradlew testDebugUnitTest lintDebug assembleRelease`
Release signing: `keystore.properties` in project root
(git-ignored, never in repo):

```
storeFile=/path/to/zayi-keyboard.jks
storePassword=...
keyAlias=zayi-keyboard
keyPassword=...
```

Enable: Settings app in Zayi Keyboard walks through turning
the keyboard on and choosing it.
