# VARIANT A — the last known good build (2026-12-21, round H)

## Base commit

- Base: `ea63a6d` — "E3: the selection toolbar is asked to hide on every collapsing frame, not once behind a latch".
- This is the commit immediately before the G1/G2 work (`9a3b130`, `b390299`), i.e. the build of the owner's
  recording 1000433530, where only the "tap in the middle of the text" flicker remained.
- `git reset --hard ea63a6d` was run first; `DebugLog.kt` was then copied from `6c37fee` (main), unchanged.
- Variant commit: `827053a`.

## Identity (installable beside the other variants)

| File | Line | Change |
| --- | --- | --- |
| `gratis-native/app/build.gradle.kts` | 17 | `applicationId = "com.gratis.app.native"` → `"com.gratis.app.native.a"` |
| `gratis-native/app/src/main/res/values/strings.xml` | 3 | `app_name` `Gratis` → `Gratis A` |

`namespace` stays `com.gratis.app` — unchanged, as instructed.

## The overlay

| File | Line | Change |
| --- | --- | --- |
| `gratis-native/app/MainActivity.kt` | 66–72 | `GratisApp(...)` wrapped in `Box(Modifier.fillMaxSize()) { ... ; DebugLog.DebugOverlay() }`; 4 imports added (`Box`, `fillMaxSize`, `Modifier`, `DebugLog`) |

## The five logged event kinds

### TAP
| File | Line | Line added |
| --- | --- | --- |
| `ui/VoiceComposer.kt` | 1559 | `DebugLog.add("TAP", "${(pos.x / density.density).toInt()},${(pos.y / density.density).toInt()}dp")` as the first statement of the first `onTap` inside `detectTapGestures` |

The file's only `detectTapGestures` has one `onTap`; `density` is the file's own `LocalDensity.current`
(line 1058) and is in scope. No `boundsInRoot` / `onGloballyPositioned` value is used.

### FOCUS
| File | Line | Line added |
| --- | --- | --- |
| `ui/VoiceComposer.kt` | 1673 | `DebugLog.add(if (it.isFocused) "FOCUS gained" else "FOCUS lost")` inside the text field's `.onFocusChanged { ... }` |

### TEXTFIELD created / disposed
| File | Line | Line added |
| --- | --- | --- |
| `ui/VoiceComposer.kt` | 1633–1636 | `DisposableEffect(Unit) { DebugLog.add("TEXTFIELD created"); onDispose { DebugLog.add("TEXTFIELD disposed") } }` |

Placed in the same composable scope as the `BasicTextField` (inside the `composer_text_viewport` box,
immediately above it), keyed on `Unit`. No animation/layout modifier was involved.

### KEYBOARD show / hide
| File | Line | Change |
| --- | --- | --- |
| `ui/KeyboardController.kt` | 42 | `DebugLog.add(if (show) "KEYBOARD show" else "KEYBOARD hide", reason)` as the FIRST line of `PlatformKeyboardController.request` |
| `ui/VoiceComposer.kt` | 981 | before `request(false, "dictation: microphone started")` |
| `ui/VoiceComposer.kt` | 1118 | before `request(false, "keyboard left: card is closing")` |
| `ui/VoiceComposer.kt` | 1243 | before `request(false, "card tap: drop the stale focus first")` |
| `ui/VoiceComposer.kt` | 1246 | before `request(true, "card tap: focus the field and raise the keyboard")` |
| `ui/VoiceComposer.kt` | 1261 | before `request(true, "card tap: keyboard already open, keep it up")` |

`PlatformKeyboardController` is the repository's only implementation of `KeyboardController`; the test fake in
`app/src/test/java/com/gratis/app/ComposerF2SelectionGateUiTest.kt` is a recording stub and is untouched.

All five composer call sites were logged. Because the caller logs before the gate, a request that a guard
skips is still visible in the overlay.

### BACK pressed
| File | Line | Change |
| --- | --- | --- |
| `ui/GratisApp.kt` | 695–698 | `DebugLog.add("BACK pressed")` as the first line inside the only `BackHandler { ... }` in `GratisApp.kt` (and the only one in `app/src/main`) |

## Static proof

`python3 scripts/check-kotlin.py` (the checker copied beside itself into `wt-h-a/scripts/`, as instructed):

```
check-kotlin: 97 file(s), 0 problems
```

The diff was re-read twice by hand: every added import exists in the Compose/AndroidX packages used by the
neighbouring imports (`androidx.compose.foundation.layout.Box`, `.fillMaxSize`, `androidx.compose.ui.Modifier`,
`com.gratis.app.ui.DebugLog`), `DebugLog` is in package `com.gratis.app.ui` so the three files in that package
need no import, and `DisposableEffect` (line 83) and `LocalDensity` (line 121) were already imported in
`VoiceComposer.kt`. No `const` declarations were added, no `when` branch was reordered, and no public signature
changed.

## Build status

NOT built and NOT installed here: this device has no JDK and building is forbidden in this round. The variant
is proved statically only (`0 problems`), exactly like the other variant worktrees.
