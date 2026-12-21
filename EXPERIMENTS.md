# EXPERIMENTS — the four-variant composer comparison (round H, 2026-12-21)

This branch is a **name, not a merge**. Nothing is combined here and nothing from the four variants is
merged into `main`. The experiments themselves live on four branches that already exist on the remote
(`h-a`, `h-b`, `h-c`, `h-d`), built by one manual CI run, and this file is the record that says so.

`four-variants.yml` has been removed from `main`'s CI, so `main` now builds only the normal app through
`native.yml`. The experiments are history: they answered their question and they are no longer built.

## What was built

One green run, **CI 50745119762**, produced one artifact named **`gratis-four-variants`** (64.5 MB) holding
four APKs, each 17,431,163 bytes. Each variant had its own `applicationId` suffix and its own launcher name,
so all four install side by side on one phone:

| variant | branch | applicationId suffix | launcher name | APK | commit |
|---|---|---|---|---|---|
| A — last good build | `h-a` | `.a` → `com.gratis.app.native.a` | Gratis A | `gratis-A-lastgood.apk` | `2c52050` |
| B — bare composer | `h-b` | `.b` → `com.gratis.app.native.b` | Gratis B | `gratis-B-bare-composer.apk` | `62e40a5` |
| C — minimal BasicTextField | `h-c` | `.c` → `com.gratis.app.native.c` | Gratis C | `gratis-C-minimal.apk` | `eb03826` |
| D — Android EditText | `h-d` | `.d` → `com.gratis.app.native.d` | Gratis D | `gratis-D-edittext.apk` | `50997c6` |

The four package ids and the four labels were read back out of the downloaded artifact's
`AndroidManifest.xml` / `resources.arsc`, and the four SHA-256 hashes differ, so these are four real builds
rather than one file copied four times.

## What each variant proved

- **A — the build from before any round-H work, with the log overlay added.** It still flickered, so the
  flicker was older than the round-H changes: nothing done in that round created it.
- **B — `main` with every focus, keyboard, gesture and toolbar mechanism deleted and the look kept.** It
  was **clean**, so the flicker came from our own machinery, not from the composer's appearance.
- **C — a separate debug screen with one bare `BasicTextField` in an `imePadding()` box and nothing else.**
  It was **clean**, so Compose's own text field is not the cause and no platform workaround is needed.
- **D — the same screen as C, but an `android.widget.EditText` inside an `AndroidView`.** It was **clean**
  too, so swapping Compose's field for the platform widget buys nothing.

## The outcome

**Variant B's composer became the real composer.** A and B between them proved the machinery was the
problem, C and D between them proved the framework was not, and the build that kept B's behaviour — the bare
composer with the same look — is the one that went on to become the shipped composer. What B deleted, line by
line, is written in `REMOVALS.md` on branch `h-b`; none of it may be put back without the owner's explicit
order. The composer is locked as of the `COMPOSER_DONE.md` rule on `main`.
