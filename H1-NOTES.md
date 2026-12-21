# H1 — the caret blinks on its own 500 ms clock, in every state

Worktree: `/storage/emulated/0/Deepseek-Harness/wt-h1`, branch `h1`, based on the bare composer `62e40a5`.

## 1. The cause, with file and line

`gratis-native/app/src/main/java/com/gratis/app/ui/VoiceComposer.kt:1118` (before this change):

```kotlin
val caretBlinking = expanded
LaunchedEffect(caretBlinking) {
    if (caretBlinking) { while (true) { delay(500); caretOn = !caretOn } } else { caretOn = true }
}
```

`expanded` is defined at line 1098 as `idle && (state == EXPANDING || state == EXPANDED)`, and the state
machine is driven by the keyboard alone (`LaunchedEffect(keyboardVisible)`), so **`expanded` is true only
while the keyboard is up**.

When the keyboard closes, `expanded` goes false. That does two things at once:

1. the `LaunchedEffect(caretBlinking)` is **cancelled** (the key changed), so the 500 ms loop dies;
2. the effect restarts with the new key and runs the **else-branch**, which writes `caretOn = true`.

The caret is then drawn solid on: `color = if (caretOn || !inBCard) Caret else Color.Transparent`
(line 1585, unchanged) draws the bar because `caretOn` is true and stays true — nothing ever writes it
again. That is the owner's 113 frames (4.6 s) of frozen caret measured with the keyboard down and text in
the box. The reference app keeps blinking there.

The line in the older version, `val caretBlinking = expanded && fieldFocused`, is not restorable:
`fieldFocused` is deleted in this branch (it was the focus machine), so the old code reads `expanded` alone.

## 2. The exact fix

One replacement in `VoiceComposer.kt`, the blink is now a clock and nothing else:

```kotlin
var caretOn by remember { mutableStateOf(true) }   // unchanged
LaunchedEffect(Unit) {
    while (true) { delay(500); caretOn = !caretOn }
}
```

Why `LaunchedEffect(Unit)` and not a keyed effect:

- An effect keyed on a state that changes is **cancelled and restarted** on every change of that state, and
  any else-branch it runs is a second, hidden writer of `caretOn`. That is the whole bug.
- Keyed on `Unit`, the effect is created once when the composer enters the composition and runs until the
  composer leaves it. It therefore survives: keyboard open, keyboard closed, card resting at the bottom,
  the tall card that keeps its height because it holds text (`keepsFullHeight`), and a return from another
  app (the composition stays alive).
- It is **not gated** on `fieldFocused` / `expanded` / `imeVisible` / window insets / focus. The owner's
  requirement is a blink in every state.

Nothing else about the caret changed: same `Caret` colour, same 5 × 66 px, same position from the text
layout, same `if (caretOn || !inBCard)` expression. `inBCard == false` (the card is fully collapsed and
empty, where a caret is not drawn at all) still overrides the blink and draws the bar, exactly as before.

## 3. The test-compile seam

`keyboardControllerOverride: KeyboardController? = null,` is back in the signature, right after
`keyboardVisibleOverride`, and it is **unused in the body**. It exists only because two locked tests name it
in their `VoiceComposer(...)` call and the whole test task otherwise fails to compile with
*"No parameter with name 'keyboardControllerOverride' found"*.

`ui/KeyboardController.kt` still exists in this branch, so nothing had to be restored from `2b46348`. The
composer still makes **zero** keyboard requests: `grep -n "\.show()\|\.hide()\|clearFocus\|requestFocus"`
over `VoiceComposer.kt` finds no call (only the microphone toasts and comments). No `PlatformKeyboardController`,
no `focusRequester`, no gate was reintroduced.

## 4. Is the blink testable with a controlled clock?

**Not really, and here is the honest reason.**

- The blink lives in `LaunchedEffect(Unit)` and drives a `mutableStateOf` read only inside a `Canvas`
  `drawRect`. The only thing a test could observe is the pixel colour of the caret bar — there is no
  semantics node, no tag with a value.
- `androidx.compose.ui.test.mainClock` (the controlled clock tests normally use) does **not** advance
  `delay()` inside a `LaunchedEffect`: Compose's `mainClock` drives frame time, while `delay` is served by
  the coroutine dispatcher's scheduler. The project's own `ComposerMotionFramesUiTest` already works around
  this by stepping frames manually and reading bounds, not by asserting on time-based state.
- Under Robolectric the effect keys off `Unit`, so there is no state to flip to force a re-run: the loop is
  either running or the composition is gone. There is no seam (no injected clock, no test-facing blink
  state) and adding one would be new machinery this variant exists to avoid.

So the blink is proven **statically** — by the shape of the effect (one writer of `caretOn`, no branch that
can pin it, no key that can cancel it) — and **on the phone**, by watching a caret with the keyboard closed
for a full second. A test that claims to prove it would have to read the drawn pixels of a Robolectric
canvas, and it is not worth the machinery. The unit-testable part of this file is the geometry
(`composerCardHeightDp`, `composerCaretTopPx`, …), not the clock.

## 5. The two locked tests, expected outcomes

Both now **compile** (that was the whole point of the ignored parameter). I cannot run them: this device has
no JDK and gradle is forbidden here, so the outcomes below are read from the test sources and from the
androidx source of the test actions they call — they are predictions, not measurements.

### `ComposerF2SelectionGateUiTest` — expected: **PASS**

`f2SelectionGesturesNeverAskTheKeyboardToHideOrShow` asserts exactly two things:

    assertTrue("a selection gesture asked the keyboard gate: ${recording.requests}. …", recording.requests.isEmpty())
    assertEquals("a selection gesture changed the text field's focus", focusedBefore, focused())

- `recording.requests.isEmpty()` — **trivially satisfied**: the composer has no keyboard gate at all, so
  nothing can be recorded through the seam.
- The focus comparison is symmetric: `focusedBefore` is taken after the setup, and
  `performTextInputSelection` + a click in the field's centre do not move focus, so before == after.

### `ComposerG1TapNoKeyboardRestartUiTest` — expected: **PASS** (both tests)

- `g1EveryTapOnTheCardMakesNoKeyboardRequest` asserts: empty `hides()`, empty `shows()`, the card height
  unchanged within 1 px, and the field still focused. All four are satisfied by this composer: it makes no
  keyboard request (empty lists), a tap edits nothing so the line count — and with it the card height —
  cannot change, and focus is not taken away by a tap on a non-focusable area.
  The one assertion I expected to be the trap is
  `assertTrue("G1: the field must be focused before the taps are measured", focused())`, and it is safe:
  `performTextInput` calls `getNodeAndFocus()`, which performs `SemanticsActions.RequestFocus` on an
  unfocused node (androidx `ui-test/TextActions.kt`), and `BasicTextField` reports `Focused` in its
  semantics.
- `g1TapBelowTheTextPutsTheCaretAtTheEnd` asserts
  `assertEquals("G1: a tap below the text must put the caret at the end", text.length, selectionEnd())`.
  This is *not* a behaviour of the deleted tap handler — it is `BasicTextField`'s own tap handling: a tap
  inside a field below the last line puts the cursor at the nearest offset, which is the end of the text.
  The composer never intercepts that touch (the caret `Canvas` has no pointer input), so the field gets it.

**The one honest risk, stated rather than hidden:** both G1 tests drive raw touches and then read
`boundsInRoot` under Robolectric. Whether the touch is hit-tested into the field at those coordinates
(`150 dp` below the card top lands in the card's bottom row on a tall card) is a harness question no static
check can answer — enough that if G1 fails, the failing assertion will be a geometry/focus one, never the
caret. If that happens, the fix belongs in the harness coordinates, not in the composer, and it must not be
done by editing the test.

Neither test was edited, weakened or deleted.

## 6. Side note for the lead

`REMOVALS.md` (worktree root) still lists row 1 `keyboardControllerOverride parameter — removed` and rows 42
and 55 describing the old `caretBlinking` effect. Both statements are now stale; they are left untouched
because this task's edit scope is the composer plus this file. The lead may want one line changed there.

## 7. ADDENDUM (main agent, same day): WHY THE BLINK IS ON `delay(500)` AND NOT ON THE FRAME CLOCK

I did not accept section 4 at first. I made the blink tick on `withFrameNanos` instead of `delay(500)`,
published the caret phase through a semantics key, and wrote `ComposerH1CaretBlinkUiTest` to step the
controlled clock in 500 ms half-periods. **That was wrong, and CI proved it the expensive way: run
50751087868 sat in "Unit and screenshot tests" for 45 minutes and had to be cancelled. A normal test step
takes 66 seconds.**

WHY IT HUNG, from the androidx source, not from a guess:

- `Recomposer.hasPendingWork` includes `broadcastFrameClock.hasAwaiters`
  (`compose/runtime/.../Recomposer.kt`, the `hasPendingWork` getter).
- A `while (true) { withFrameNanos { ... } }` coroutine therefore keeps at least one frame awaiter for the
  whole life of the composition, so the recomposer is NEVER idle while the composer is on screen.
- Compose's test rule's `waitForIdle()` waits for exactly that to become false and advances the clock for
  ever. Every one of the ~250 existing tests that puts `VoiceComposer` on screen and calls `waitForIdle()`
  hung, on the first frame of the suite.

AND WHY `delay(500)` CANNOT BE CONTROLLED BY `mainClock`, also from the source:

- The effects run on `AndroidUiDispatcher`, which is a plain `CoroutineDispatcher` - it does NOT implement
  `Delay` (`compose/ui/ui/src/androidMain/.../AndroidUiDispatcher.android.kt`). `delay()` therefore falls
  back to kotlinx-coroutines' real-time timer, which `mainClock.advanceTimeBy` has no control over.

So section 4's conclusion stands, now for a proven reason: **the blink is not testable with a controlled
clock without breaking the whole suite.** It is proven statically (one writer, no keyed effect, no branch
that can pin it) and NOT VERIFIED on the glass until the owner watches a closed-keyboard caret for a second.
The frame-clock change, the semantics key, the `COMPOSER_CARET_BLINK_NS` constant and
`ComposerH1CaretBlinkUiTest.kt` were all reverted; the composer is byte-identical to `79c9dda`.

Two further test expectations, read from the locked sources and NOT yet run against the bare composer:

- `ComposerMotionFramesUiTest.e2CloseWithSevenLinesMovesFluidly` and `e3TheToolbarIsGoneOnTheFirstCloseFrame`
  assert `toolbarHides.size > hidesBeforeClose` after the keyboard leaves. The bare composer never calls
  `LocalTextToolbar.hide()` (that call was deleted with the rest of the toolbar code), so these are
  EXPECTED TO FAIL on this composer.
- `ComposerToolbarFrameOrderUiTest` (both tests) asserts the same hide request, for the same reason.

They are the only tests in the suite that name behaviour variant B deliberately removed. They were not
edited, weakened or deleted here.
