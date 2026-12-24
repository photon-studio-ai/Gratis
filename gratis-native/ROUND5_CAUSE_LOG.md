# ROUND 5 — CAUSE LOG (written BEFORE each fix; one commit per numbered item)

The build before this round is commit `4230c1d` (run 51536194019, v1.8). Every cause below was read from
that code; each item's commit fixes it and its tests.

## ITEM 1 — TEXT FIELD WITH ATTACHMENTS (most important)

**Symptom.** The text field and its caret disappear when a file is attached.

**Cause (file and lines in the build before this round).**
1. `ui/VoiceComposer.kt:1724` (the card's height) was still the old two-row height plus the attachment
   lift: `height = (rest + (openHeight - rest) * visualOpen) + attachmentLiftPx`. With an attachment the
   lift was 270 px, so the card was `155 + 270 = 425` px when the keyboard was down.
2. At the same time `ui/VoiceComposer.kt:1780` pushed the text row down by the same 270 px:
   `top = COMPOSER_TEXT_TOP_PAD_DP (44.5 px) + attachmentLiftPx` = 314.5 px. The 66 px text row therefore
   occupied 314.5..380.5 px inside a 425 px card, while the bottom controls row (aligned to the card's
   bottom) occupied 270..425 px and is drawn AFTER the text row. The controls row covered the field and
   the caret completely - the field was composed and editable but painted UNDER the buttons.
3. `ui/VoiceComposer.kt` had no `FocusRequester` or keyboard request at all (the earlier round removed
   them), and `ui/ChatScreen.kt`'s picker callbacks only added the attachment: after the picker returned
   nothing focused the field and nothing asked the keyboard to show, so the user could not type.

**Fix.** The box becomes the owner's three-row layout: box height with attachments = 572 px for one line
(+66 px per extra line), computed from ONE shared value with the field's own row inside it: thumbnails
22..286, text row 330..396 (centre 363), buttons 445.5..544.5 (centre 495), bottom 572. The text top pad
is 44.5 + the lift where the lift is the whole extra block (285.5 px); the buttons row stays pinned to the
bottom. With attachments the field is always in its open position (x 82, all lines shown), even with no
text and the keyboard down. A `focusRequestToken` seam focuses the field and shows the keyboard when the
picker callback returns (token 0 = never, so the locked "no keyboard request" tests still hold).

## ITEM 2 — THUMBNAILS

**Cause.** Round 4's numbers: 214 px tiles, 20 px from the box's left, 24 px from its top, 28 px gaps, a
44 px #E4E4E0 remove circle 40 px in from the top-right corner, a duration chip inset 18 px, no ring
spinner (an arc), no tappable tile, and only two right-hand buttons (mic + send/voice) with no separate
voice (five bars) circle while an attachment is present. The owner's numbers in item 2 replace them.
The old remove circle also had no ring, so on a white photo its light-grey edge was invisible; the new
one is 66 px #EDEDED with a dark X and a thin dark ring so the disc reads on white.

## ITEM 3 — NO INVENTED TEXT

**Cause (file and lines in the build before this round).**
1. `ui/ChatScreen.kt` `send()` built the user's message text (`prompt`): when there was an image and no
   text it used `"Please analyze this image."`; with attachments and no parts it used
   `"Please look at the attachments."`; text files appended `"Attached file: <name>\n\n<content>"`;
   videos/files appended `"[Attached video: ...]"` / `"[Attached file: ...]"`. That invented text was
   stored as the user's message.
2. `data/ChatRepository.kt:75` titles a new chat from the first user message's text
   (`shortTitle(text)`), so a file-only send was titled "Please analyze this image".
3. `ui/ChatScreen.kt` `MessageBubble` drew the attachments INSIDE the user bubble and always drew a
   bubble even when the text was empty.
4. `ui/ChatScreen.kt` history gave `imageBase64` to every message for every provider, and
   `ProviderClient.geminiBody`/`openAiBody` put it in the request for gemini and all OpenAI-style
   providers including NVIDIA, whose Llama models here are text-only; videos and files were never sent
   anywhere, and nothing told the user.
**Fix.** The user's message text is exactly what was typed (empty allowed); attachments are stored
separately and drawn right-aligned above the text bubble, with no bubble when there is no text; the title
comes only from the typed text (empty -> "New chat"). The model's input is computed honestly and a chat
note says what was NOT sent (see item 3 section in COMPOSER_DONE.md for the per-model table).

## ITEM 4 — PREVIEW

**Cause.** No preview existed: a thumbnail only had its remove circle (top-right) and no tap handler, no
image viewer, no video player and no file page; sent-message attachments were not tappable.

## ITEM 5 — ADD ANIMATION

**Cause.** Round 4 animated only a 270 px `attachmentLiftPx` added on top of a card whose base height
still came from the keyboard morph (`visualOpen`), while the new row (text field + its row) appeared at
once because the field was not part of the height value: the visible box grew by the field's row and the
thumbnails' row through two different values, and the thumbnails' 65/90/99/100 % table animated only the
tile scale - the box did not follow it. In the owner's layout the box's full height for one line is
572 px = 287 (open one line) + 285.5 (attachment block); the add now animates ONE value from the current
height to `open + 285.5` on the owner's 33 ms stops, and the box height, the greeting and the tile flight
read that same value in the same frame. The X fades in after landing.

## ITEM 6 — REMOVE ANIMATION

**Cause.** After round 4 the same one-value rule holds (the block is 285.5 px now); the remove tables are
kept exactly (middle: X to a dot and fade 200 ms while the rest slide 40/62/74/90/100 % over 165 ms, box
height unchanged; last: tile to its top-left in 100 ms, X 200 ms, box 7/27/41/63/79/90/96/99/100 % at
33 ms steps, greeting in the same frames). With no text the dark voice circle fades with the block and
the white disc cross-fades the send arrow to the voice glyph. The old bug fixed in round 4 (X ran after
the slide) is kept fixed (concurrent).

## ITEM 7 — SHEETS

**Cause (file and lines in the build before this round).**
1. `ui/ModelMenuSheet.kt` / `ui/AddToChatMenu.kt` wrapped their pages in `Crossfade(tween(200))`, which
   composes the OLD and NEW page at the same time for the whole 200 ms: the owner saw both drawn at once.
2. The page height and the content swap used the same 200 ms clock with no separate 70 ms fade-out of
   the old content, so the old content was still visible while the height was already moving.
3. `ui/GratisSheetHost.kt`'s Dialog window kept the platform's default Dialog window animation and flags:
   on some devices the dialog window's own enter/exit animation and dim run on top of ours, so after the
   sheet's 150 ms slide the window could still be fading / the page could be revealed with a stale
   frame (the "leftover sheet" / "half-drawn bottom bar" the owner saw). Our own close already slides
   the sheet fully off screen (top = screen height) and fades the 60 % scrim with the same `currentTop`
   value; the window animation is now cleared, the window is translucent with no dim flags, and the
   overlay is removed on the exact frame the close ends.
4. The open table (78/88/96/98/100 % at 33 ms steps) and the rows/models are kept.

## ITEM 2 COMMIT NOTE
The item-2 visual changes to `ui/ComposerAttachmentStrip.kt` and the voice (five-bars) circle in
`ui/VoiceComposer.kt` landed in commit `a609b77` (the item-1 compile fix had to touch the same two files
and was pushed together with them). This commit adds the item-2 tests and the ledger note; no layout
number changed here.
