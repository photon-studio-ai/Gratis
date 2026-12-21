# VARIANT C — the minimal screen

Build of the free **C** variant of the four-APK keyboard comparison (owner's round H, 2026-12-21).
Question it answers: **when the keyboard flickers, is the composer's logic doing it, or the platform?**

This variant is deliberately almost empty: a dark page and ONE plain `BasicTextField` in a rounded box at
the bottom, pushed up by `imePadding()` and nothing else. If the flicker still happens here, no line of the
composer's logic can be the cause. If it does not, the composer is the cause.

## Files touched (one commit)

| File | Change |
| --- | --- |
| `gratis-native/app/build.gradle.kts` | `applicationId` → `com.gratis.app.native.c` (installs beside the other variants); `namespace` unchanged, so the Kotlin package stays `com.gratis.app` |
| `gratis-native/app/src/main/res/values/strings.xml` | `app_name` → `Gratis C` |
| `gratis-native/app/src/main/java/com/gratis/app/ui/MinimalDebugScreen.kt` | **new** — the whole screen (114 lines) |
| `gratis-native/app/src/main/java/com/gratis/app/MainActivity.kt` | `setContent` now shows `MinimalDebugScreen()` + `DebugLog.DebugOverlay()` inside `GratisTheme(darkTheme = true)`; unused imports removed |
| `scripts/check-kotlin.py` | copied from the checkout root so the check runs inside this worktree |

`DebugLog.kt` was **read only** and not changed. `AndroidManifest.xml` was not changed:
`android:windowSoftInputMode="adjustResize"` is already on `MainActivity`.

## What the screen contains

- Root `Box`: `fillMaxSize()`, background `Color(0xFF151515)`, content aligned `BottomCenter`.
- Bottom `Box`: `fillMaxWidth()`, `imePadding()`, `background(Color(0xFF20201E), RoundedCornerShape(28.dp))`,
  `border(1.dp, Color(0xFF363636), shape)`, inner padding 16.dp horizontal / 14.dp vertical.
- Inside it: one `BasicTextField` (`TextStyle(color = Color(0xFFFAF8F7), fontSize = 16.sp)`,
  `cursorBrush = SolidColor(Color(0xFFDB6B4A))`, `maxLines = 7`), with the placeholder `Text("Message",
  color = Color(0xFF7E7D79))` drawn underneath while the text is empty.
- Nothing else: no ViewModel, greeting, card, toolbar, selection code, `focusRequester`,
  `keyboardController`, `LaunchedEffect`, custom inset maths or animation.

## The five logged events

| Event | Where |
| --- | --- |
| `TEXTFIELD created` | `DisposableEffect(Unit)` beside the field |
| `TEXTFIELD disposed` | its `onDispose` |
| `FOCUS gained` / `FOCUS lost` | `Modifier.onFocusChanged` on the field |
| `TAP x,y dp` | `pointerInput` on the dark root, `awaitEachGesture` + `awaitFirstDown` only — it never calls `consume()`, so taps still reach the field |
| `KEYBOARD show` / `KEYBOARD hide` | `WindowInsets.isImeVisible` flip, logged from a `SideEffect` (the screen never asks for the keyboard itself) |

The keyboard is watched through `isImeVisible`, which is `@ExperimentalLayoutApi`, so the composable carries
`@OptIn(ExperimentalLayoutApi::class)` — the same opt-in `VoiceComposer.kt` already uses for the same API.

## Static proof

```
$ python3 scripts/check-kotlin.py
check-kotlin: 99 file(s), 0 problems
```

Exit code 0. The checker does not type-check, so the diff was also read twice by hand: every import resolves
(`androidx.compose.foundation.layout.imePadding`, `...layout.isImeVisible`, `...gestures.awaitEachGesture`,
`...gestures.awaitFirstDown`, `androidx.compose.ui.focus.onFocusChanged`, `...input.pointer.pointerInput`,
`androidx.compose.foundation.text.BasicTextField`, `...graphics.SolidColor`, `...text.TextStyle`), every name
used is declared, and no removed usage kept its import.

Not proven here: compilation. This device has no JDK, so no Gradle build was run; the APK must be built on
the phone or in CI. `check-kotlin.py` is a static check and is not a compile.

## How to read the result

| Observed in variant C | Conclusion |
| --- | --- |
| The flicker still happens | The composer's logic is innocent; the platform/IME is at fault |
| No flicker | The composer is guilty — compare the five logged events against the full build's log |
