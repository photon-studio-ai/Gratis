# VARIANT B — EXACTLY WHAT WAS REMOVED, AND WHERE

This is the list the owner asked for: which file, which line, what went. Line numbers are on **main**
(`4f43359` + the DebugLog commit `6c37fee`) *before* variant B touched anything; the file is
`gratis-native/app/src/main/java/com/gratis/app/ui/VoiceComposer.kt` unless a row says otherwise.

The rule for this build: when in doubt, remove it. B is allowed to lose features. It is not allowed to keep
a clever piece of code because it "looked needed". The look, the 2 px outline, the corner radius, the
colours, the buttons and the growth with the text all survive.

| # | what was removed | file | line(s) on main | why it went |
|---|---|---|---|---|
| 1 | `keyboardControllerOverride` parameter | VoiceComposer.kt | 924 | the test-only injection point for the keyboard gate; with no gate there is nothing to inject |
| 2 | `val keyboard = LocalSoftwareKeyboardController.current` | VoiceComposer.kt | 927 | B never asks the keyboard for anything |
| 3 | `val focusRequester = remember { FocusRequester() }` | VoiceComposer.kt | 931 | B never requests focus; the field owns it |
| 4 | `PlatformKeyboardController(keyboard, focus, focusRequester)` | VoiceComposer.kt | 933 | the one-gate wrapper, deleted |
| 5 | `val keyboardController: KeyboardController = ...` | VoiceComposer.kt | 935 | the object every focus/keyboard call went through |
| 6 | `keyboardController.request(show = false, reason = "dictation: microphone started")` | VoiceComposer.kt | 981 | starting the mic no longer lowers the keyboard on purpose |
| 7 | `var fieldFocused by remember { mutableStateOf(false) }` | VoiceComposer.kt | 1048 | the app's own shadow copy of the field's focus state |
| 8 | `var focusTap by remember { mutableStateOf(0) }` | VoiceComposer.kt | 1052 | the counter that drove the card-tap focus effect |
| 9 | `LaunchedEffect(insetShrinking)` and its close-clock arming | VoiceComposer.kt | 1087–1110 | the custom inset animation; `imePadding()` replaces it |
| 10 | `LaunchedEffect(keyboardVisible)` hiding the keyboard on close | VoiceComposer.kt | 1116–1130 | B never tells the keyboard to go; the user does |
| 11 | `val textToolbar = LocalTextToolbar.current` | VoiceComposer.kt | 1137 | the custom selection-toolbar handle |
| 12 | `textToolbar.hide()` | VoiceComposer.kt | 1172 | the custom selection-toolbar dismissal |
| 13 | `LaunchedEffect(focusTap)` — the hide/`delay(30)`/show triple | VoiceComposer.kt | 1243–1293 | the card-tap focus machinery, and the one that caused G1 |
| 14 | the whole `openComposer()` focus logic and every caller | VoiceComposer.kt | ~1235–1300, 1599 | nothing on the card asks for focus any more |
| 15 | `Modifier.pointerInput { detectTapGestures(onTap = …) }` on the card body | VoiceComposer.kt | 1596–1610 | the card's own touch target, and the only thing that could consume a tap meant for the field |
| 16 | `.systemGestureExclusion { coords -> … }` (left strip) | VoiceComposer.kt | 1560–1564 | the back-gesture exclusion |
| 17 | `.systemGestureExclusion { coords -> … }` (right strip) | VoiceComposer.kt | 1565–1569 | the back-gesture exclusion |
| 18 | `.focusRequester(focusRequester)` on the text field | VoiceComposer.kt | 1706 | nothing in B requests focus |
| 19 | `.onFocusChanged { fieldFocused = it.isFocused }` on the field | VoiceComposer.kt | 1707 | the field keeps its focus entirely to itself |
| 20 | the custom card lift (`translationY`, `composerReopenLiftPx`, `composerCloseLiftPx`, the live inset maths) | VoiceComposer.kt | 1208–1235 region | replaced by `Modifier.imePadding()` on the composer root, which is the owner's order for this variant |
| 21 | imports of all of the above | VoiceComposer.kt | 48, 90, 91, 123, 126 | `systemGestureExclusion`, `detectTapGestures`, `FocusRequester`, `focusRequester`, `LocalTextToolbar`, `LocalSoftwareKeyboardController` |

## Deliberately KEPT, and why that is not a half-job

| kept | why |
|---|---|
| `.padding(bottom = navBarOnlyDp)` on the card | it is the **static gesture-bar height**, not keyboard machinery. `imePadding()` adds nothing while the IME is down, so without this line the card would sit under the gesture bar — a layout regression that would give "the card moved" a second, unrelated cause and make the whole comparison worthless. |
| the height measurement that grows the card with the text | it is the look, and the owner asked for growth to survive. It reads no focus state and no inset. |
| the send button and `onSend` | sending is the one job the brief said the wrapper may still serve. |
| `LaunchedEffect(caretBlinking)` | it blinks the caret. It used to also test `fieldFocused`; in B it tests `expanded` only, because `fieldFocused` was deleted and keeping a dead variable alive to blink a cursor would be exactly the leftover machinery this build exists to remove. |
| the speech `DisposableEffect` | it cancels dictation on dispose. No focus, no keyboard. |
| the DebugLog calls | they are the measurement, and they observe without consuming: the TAP logger runs on the `Initial` pass and never calls `consume()`, so every tap still reaches the field. |

## The one thing that was NOT removed but moved

The keyboard travel. On main it was a hand-written lift driven by the live IME inset. In B it is
`Modifier.imePadding()` on the composer root — one line, the platform's own animation, nothing of ours.

## Static check

`check-kotlin: 98 file(s), 0 problems` — and it does **not** type-check, so every deletion was also checked
by grepping for the removed symbol across the file. The one error found that way was real and is worth
recording: `caretBlinking` still read `fieldFocused` after `fieldFocused` was deleted (row 7). It was caught
by reading the diff, not by the checker, and fixed before commit.
