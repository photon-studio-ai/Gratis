# ROUND 12 — CAUSES, LOGGED BEFORE THE FIXES

Owner's order, 2026-12-27. Change only: (1) photos and videos rejected/dropped, (2) wrong provider-key
line under file errors, (3) thumbnails drawn outside the composer's thumbnail row right after a pick.
Video rule chosen by the owner: **B** — keep the content URI, `takePersistableUriPermission`, never read a
whole video into memory, never copy it at send time, only send bytes if a model really accepts video.

## ITEM 1 — A NORMAL CAMERA PHOTO IS REJECTED, A 15 s VIDEO DISAPPEARS

### Cause A — the size limit that rejects a normal photo
`ChatAttachmentStore.MAX_IMAGE_BYTES = 5 * 1024 * 1024` (5 MB) is the limit, and it is enforced on the
photo path in two places:

- `ChatScreen.kt:839` (Photos picker, image branch): `readUriBytes(uri, ChatAttachmentStore.MAX_IMAGE_BYTES)`
  — the stream reader throws `IllegalArgumentException("That file is too large.")` as soon as the text
  exceeds the cap (`ChatScreen.kt:732`), and the catch at `ChatScreen.kt:849` prints that message.
- `ChatScreen.kt:529` (camera path): `if (bytes.size > ChatAttachmentStore.MAX_IMAGE_BYTES) throw
  IllegalArgumentException("Images must be 5 MB or smaller.")` — and it reads the whole file with
  `file.readBytes()` first, so the check is also a memory problem.

A normal 12 MP phone photo is 4–8 MB, so a normal camera photo can hit either line. That is the exact
message the owner saw.

### Cause B — the line that removes the attachment
`ChatScreen.kt:809` (Photos picker, video branch):

```
attachmentState.value = attachmentState.value.filterNot { it.id == id }
```

It runs when `readUriBytes(uri, MAX_ATTACHMENT_BYTES)` (line 800) or the save fails. `MAX_ATTACHMENT_BYTES`
is 20 MB (`ChatAttachmentStore.kt:145`), so a 15 s video over 20 MB throws "That file is too large." and the
tile is deleted. The deletion happens in the coroutine that runs AFTER the duration and the first frame are
published (lines 777–797), which is why the owner sees the tile, then its thumbnail, and only then the tile
vanishing "once its thumbnail loads".

The same removal exists on the Record-video path (`ChatScreen.kt:661`) and on the file picker
(`ChatScreen.kt:867`).

### Cause C — the whole file is loaded into memory
`readUriBytes` builds a `ByteArrayOutputStream` of the entire file, twice over (once for the read, once for
`toByteArray`), and the bytes are then kept in the `ComposerAttachment` list until send, and saved again with
`saveAny`. A 100 MB video is a 100–200 MB heap spike, which is the second reason nothing large can attach.

### Fix (owner's rules)
- Photos: never reject on size. Read a small head for bounds + EXIF rotation, decode a SAMPLED copy, write
  our own JPEG (long side ≤ 2048, quality 90, rotation applied) as the bytes that go to a model, and keep
  the original in private storage for the preview. No whole-file byte array in memory.
- Videos: keep the content URI + `takePersistableUriPermission` (logged and reported when Android refuses),
  read thumbnail and duration straight from the URI, never read the bytes, never copy at send time.
- Record video: record into `filesDir/chat_recordings/` (permanent), not the cache.
- A sent video keeps its URI; the message survives the original being deleted and then shows
  "Video no longer available" instead of crashing or removing itself silently.
- Tests: a >12 MB photo and a >100 MB video.

## ITEM 2 — "Add or check a provider key in Settings" UNDER A FILE ERROR

### Cause
`ChatScreen.kt:1647` draws that line inside the single `if (error.isNotBlank())` block, so it is printed
for EVERY error string, file and pick errors included, and nothing but another pick or a successful send
clears `error`. There is no distinction between "the provider/key failed" and "this file failed".

### Fix
One error state becomes two: the file/pick error (its own line, naming the file problem) and the
provider/key error. The "Add or check a provider key in Settings." line is drawn only when the failed send
was a key/provider failure. A file error clears on the next pick and when the user types.

## ITEM 3 — THE NEW THUMBNAIL IS STILL DRAWN OVER "+" AND "ASK GRATIS"

### Which build has the round-11 change
The round-11 add fix is in `cbab478` and is in the APK `gratis-composer-v1.15.apk` (code commit `7c92839`,
CI run `52068963220`). The owner's recording is 27 Dec 13:09, after that APK was published (27 Dec 12:38),
so the recording is of a build that already has it.

### Cause
The composer card's own `Surface` clips its content, but the CARD's height only reaches its animated value
through `Modifier.layout` in `VoiceComposer.kt:1802-1815`, while the strip is a child of the same box and is
placed with `align(Alignment.TopStart)` + `fillMaxSize` (`VoiceComposer.kt:1839-1849`). During the 150 ms
growth the strip is laid out against the card's *current* (short) box, so the part of the row under the
card's old top edge is drawn outside the content area the card will have; and the removal ghost
(`ComposerAttachmentRemovalGhost`) is deliberately drawn OUTSIDE the card, in the root `Box`. In short:
nothing guarantees "inside the thumbnail row" — there is no clip at the row's own rect.

### Fix
Clip the trim: the strip gets its own hard clip to the thumbnail row's rectangle, and the row's rectangle is
placed relative to the card's CURRENT top, so at no frame can a tile, its spinner or its X be drawn above
the card's own top edge (over "+" or "Ask Gratis"). The removal ghost keeps its pinned behaviour but is also
clipped to the card's current bounds. Proven with a test that samples the drawn pixels frame by frame right
after a pick and asserts that nothing of the tile is outside the row.
