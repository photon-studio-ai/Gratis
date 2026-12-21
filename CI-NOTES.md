# How to get the four APKs

This page is for the owner. It says, in plain words, what to tap to get the four comparison APKs and what
to do with them. You do not need to understand the workflow file.

## 1. Start the run

1. On a computer or in the phone browser, open the build repository: `photon-studio-ai/Gratis`.
2. Tap the **Actions** tab at the top.
3. In the left list, tap **four-variants**.
4. On the right, tap the **Run workflow** button, choose the branch `h-ci`, and tap the green
   **Run workflow** button again to confirm.
5. Wait. Four builds run at the same time, one per variant. Expect about 4 to 8 minutes.

The run is done when the list shows a green tick next to it. A grey or red mark in one variant's box does
not stop the other three - that is on purpose, so you still get whatever did compile.

## 2. Download the APKs

1. Open the finished run (tap it in the list).
2. Scroll to the bottom to the **Artifacts** box.
3. Tap **gratis-four-variants**. A `.zip` file downloads.
4. Unzip it. Inside are up to four `.apk` files:
   - `gratis-A-lastgood.apk` — variant A, the last known good build
   - `gratis-B-bare-composer.apk` — variant B, Compose stripped bare
   - `gratis-C-minimal.apk` — variant C, one plain text box
   - `gratis-D-edittext.apk` — variant D, the Android EditText

If only some of the four are there, the missing ones did not compile. Open the failed variant's job in the
run log to see its error. The step called **Show which variants made it** also prints the exact list of
files the run produced.

## 3. Install them on the phone

Every APK has the same app name and the same package, so **installing one replaces the previous one**. You
cannot have two of them side by side. Test them one at a time.

1. Copy the four APKs to the phone, or download them straight onto the phone.
2. Tap one APK in the Files app.
3. Allow "install unknown apps" for the Files app if the phone asks. This is normal for an APK you
   installed yourself.
4. Tap **Install**. If the phone asks to update the existing Gratis, tap **Update**.
5. Open Gratis, use the keyboard and the chat box, and note what feels wrong.
6. Repeat with the next APK: tap it, update, test.

Do this in the order A, B, C, D. A is the baseline, so the others are compared against it.

## What this workflow does NOT do

- It does not run the unit tests. It is four `assembleDebug` builds made to compare the keyboard behaviour
  by hand. The test suite runs in the `native` workflow, which is where a passing or failing test count
  comes from.
- It does not install anything for you. Installing is a tap on the phone, as in step 3 above.
