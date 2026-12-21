# VARIANT D — EditText inside AndroidView

Built 2026-12-21 in worktree `/storage/emulated/0/Deepseek-Harness/wt-h-d` (branch `h-d`).
This build answers one question: when the composer flickers while the keyboard opens, is the cause
inside Compose's text field, or does a plain Android `EditText` do it too?

The screen is the same look as variant C **by construction** (same colours, same bottom box, same
insets), and differs in exactly one thing: the field is an `android.widget.EditText` hosted by
`AndroidView` instead of a Compose `BasicTextField`. No ViewModel, no greeting, no toolbar, no
selection code, no focus requester, no keyboard controller, no animation, no custom inset maths.

## Colour clash, and how it was solved

`android.graphics.Color` and `androidx.compose.ui.graphics.Color` cannot both be imported plainly.
A Kotlin import alias (`as AndroidColor`) fixes that at compile time, but the repo's static checker
`scripts/check-kotlin.py` does not understand aliases and reported it as unresolved. Since the check
must print 0 problems, the Android side is written **fully qualified** (`android.graphics.Color.TRANSPARENT`,
`android.graphics.Color.parseColor(...)`) and the plain `Color` import stays Compose's. Both resolve; the
check is clean.

## Files touched

| File | Change |
|---|---|
| `gratis-native/app/build.gradle.kts` | `applicationId` → `com.gratis.app.native.d` (namespace unchanged) |
| `gratis-native/app/src/main/res/values/strings.xml` | `app_name` → `Gratis D` |
| `gratis-native/app/src/main/java/com/gratis/app/ui/EditTextDebugScreen.kt` | **new** — the minimal screen |
| `gratis-native/app/src/main/java/com/gratis/app/MainActivity.kt` | `setContent` now opens `EditTextDebugScreen()` + `DebugLog.DebugOverlay()`; unused imports removed |
| `scripts/check-kotlin.py` | copied in so the check can be re-run from this worktree |
| `gratis-native/app/src/main/java/com/gratis/app/ui/DebugLog.kt` | read only, **not modified** |

## The screen

- Root `Box(fillMaxSize, background #151515)`.
- One bottom `Box`: full width, `RoundedCornerShape(28.dp)`, `background #20201E`,
  `border(1.dp, #363636)`, padding 16 dp horizontal / 14 dp vertical, pushed up only by `imePadding()`.
- One `AndroidView { EditText }` configured as specified: transparent background, text `#FAF8F7`,
  hint `#7E7D79` ("Message"), 16 sp, multiline with sentence caps, `minLines` 1 / `maxLines` 7,
  `Gravity.TOP or Gravity.START`, zero padding, `setLineSpacing(0f, 1.0f)`. No height rules beyond
  `maxLines`.

## Logging (for the comparison)

- `TEXTFIELD created` in `factory`, `TEXTFIELD disposed` in `onRelease`.
- `FOCUS gained` / `FOCUS lost` from the EditText's `OnFocusChangeListener`.
- `TAP x,ydp` from a `pointerInput` on the root, observing on `PointerEventPass.Initial` and **never
  consuming**, so tap-and-focus behaviour is unchanged.

## Proof

`python3 scripts/check-kotlin.py`:

```
check-kotlin: 99 file(s), 0 problems
```

It does not type-check. The imports were read twice; each resolves to a real symbol:
`androidx.compose.ui.viewinterop.AndroidView`, `android.widget.EditText`, `android.view.Gravity`,
`android.view.View`, `android.text.InputType`, `android.text.TextWatcher`, `android.text.Editable`,
`android.util.TypedValue`, `androidx.compose.ui.input.pointer.PointerEventPass`,
`androidx.compose.foundation.layout.imePadding`, plus fully-qualified `android.graphics.Color`.
Not built or installed here: there is no JDK on this device, so the APK is built on the phone as usual.
