# The permanent release key — click-by-click on a phone

**Why:** until now every CI build was signed with a throw-away debug key, so Android thought each build
was from a different app and you had to **uninstall** Gratis before installing the next one. One permanent
key fixes that: after **one last uninstall**, every future build installs over the previous one.

**What you do:** give GitHub a short-lived permission token, press one button, delete the token. The key
is created on GitHub's build machine and stored only in GitHub's encrypted repository secrets. It is never
printed in a log, never shown on screen, and never committed to the repository.

**The four secrets the build uses** (all created for you by the button in Part 3):

| Secret name | What it holds |
|---|---|
| `GRATIS_RELEASE_KEYSTORE_BASE64` | the keystore file (`release.jks`), base64-encoded |
| `GRATIS_RELEASE_STORE_PASSWORD` | the keystore password (random 32 letters/digits) |
| `GRATIS_RELEASE_KEY_ALIAS` | `gratis-release` |
| `GRATIS_RELEASE_KEY_PASSWORD` | the same password |

The one extra temporary secret you add yourself is `GRATIS_KEY_SETUP_TOKEN` (Part 2). You delete it in
Part 4.

---

## Part 1 — make a short-lived token (about 2 minutes)

Do this in **Chrome on the phone**.

1. Go to `github.com` and sign in.
2. Tap the browser menu (the three dots `⋮` at the top right) and tick **Desktop site**. (The desktop
   page is easier to use for this.)
3. Tap your profile picture (top right) → **Settings**.
4. Scroll the left list to the bottom → tap **Developer settings**.
5. Tap **Personal access tokens** → **Tokens (classic)**.
6. Tap **Generate new token** → **Generate new token (classic)**. (GitHub may ask you to confirm your
   password or a code.)
7. In **Note** type: `gratis-release-key-setup`
8. In **Expiration** choose: **7 days**.
9. In **Select scopes** tick the first box: **repo**.
10. Scroll down → tap the green **Generate token** button. Tap the copy icon (two squares) next to the
    token. Keep it in the clipboard (or paste it in a notes app): this is the only time it is shown.

## Part 2 — put the token in the repository (one secret)

11. Go to `github.com/photon-studio-ai/Gratis`.
12. Tap **Settings** (the gear, at the right end of the repository's top bar).
13. In the left list tap **Secrets and variables** → **Actions**.
14. Tap the green **New repository secret** button.
15. **Name:** `GRATIS_KEY_SETUP_TOKEN`
16. **Secret:** paste the token from step 10.
17. Tap **Add secret**.

## Part 3 — create the permanent key with one button

18. Tap the **Actions** tab at the top of the repository.
19. In the left list tap **release-key-setup**.
20. Tap **Run workflow** (right side). Leave the branch as **main**. Type `YES` in the **confirm** box.
    Tap the green **Run workflow** button.
21. Wait about 1 minute. Tap the new run. Tap the job **create the permanent key and store the four
    secrets**, then open the step **Create the key and store the four secrets (values never printed)**.
22. Copy these two lines from the step's log:

    ```
    OWNER: CN=Gratis, OU=Gratis, O=Gratis, C=BD
    SHA256: AB:CD:...   (your key's own fingerprint)
    ```

    **That SHA256 is the certificate fingerprint of your permanent key.** Also check that
    `SECRETS SET (4 of 4)` lists the four `GRATIS_RELEASE_*` names above.
23. The last step of the run, **Start the next native build with the new key**, starts the
    `native` build for you (if it could not, run it by hand: Actions → **native** → **Run workflow**).

## Part 4 — delete the temporary token (do this right away)

24. Repository → **Settings** → **Secrets and variables** → **Actions**. Find
    `GRATIS_KEY_SETUP_TOKEN` → tap the bin/remove icon → confirm.
25. Profile picture → **Settings** → **Developer settings** → **Personal access tokens** →
    **Tokens (classic)**. Find `gratis-release-key-setup` → **Delete**.

From now on the repository holds only the four `GRATIS_RELEASE_*` secrets, and nothing in the repository
or the logs contains the key or its password.

## Part 5 — install the first permanent-key build (one last uninstall)

26. Open **Actions** → the newest **native** run → the job
    **assembleDebug + assembleRelease + unit + screenshot tests** → the step
    **Verify the release APK is debuggable=false and report its signer**.
27. Check two things:

    ```
    SIGNER: permanent release key in use (CN=CN=Gratis, OU=Gratis, O=Gratis, C=BD)
    SIGNER_CERT_SHA256=<must equal the SHA256 from step 22>
    ```

    If it says `SIGNER: DEBUG KEY FALLBACK`, the four secrets are not all present — redo Part 3 and
    check the four names in Settings → Secrets and variables → Actions.
28. Download the run's artifact `gratis-native-<number>`, take `app-release.apk`.
29. **Uninstall the old Gratis on the phone ONE LAST TIME**, install this APK, and open it. From now on
    every build signed by this key installs **over** the previous one — no more uninstalling.

Every later `native` run prints the same `SIGNER_CERT_SHA256` line, so you can always see that the same
key was used.

---

## If something goes wrong

| What you see | What it means / what to do |
|---|---|
| `The setup token was rejected by GitHub` (403 / `Resource not accessible by personal access token`) | The token cannot write secrets. Make a new token in Part 1 with the **repo** box ticked (or a fine-grained token with **Secrets: Read and write** on this repository), update `GRATIS_KEY_SETUP_TOKEN`, run again. |
| `Refusing to replace an existing permanent release key` | A key already exists. Do nothing — just run **native**. Only run `release-key-setup` again with `replace_existing = YES` if you truly want a **new** key (every install will then need one uninstall). |
| `GRATIS_RELEASE_KEYSTORE_BASE64 is set but ... secrets are missing` | Only part of the four secrets exists. Re-run `release-key-setup` (delete the existing `GRATIS_RELEASE_*` secrets first if needed). |
| `the release APK was signed with the Android Debug key even though the permanent release keystore was staged` | The staged keystore could not be used by the build (wrong alias/password). Re-run `release-key-setup` with `replace_existing = YES`, then `native`. |
| `SIGNER: DEBUG KEY FALLBACK` | The four secrets are not set. Do Parts 1–4. Until then every build has a new key and needs an uninstall. |

## If you already have your own keystore (for example from a computer)

You can skip Parts 1–4 and add the four secrets yourself in Settings → Secrets and variables → Actions
→ New repository secret:

1. `GRATIS_RELEASE_KEYSTORE_BASE64` = the keystore file encoded with `base64 -w0 release.jks`
   (one long line, no spaces).
2. `GRATIS_RELEASE_STORE_PASSWORD` = the store password.
3. `GRATIS_RELEASE_KEY_ALIAS` = the key alias in that keystore.
4. `GRATIS_RELEASE_KEY_PASSWORD` = the key password.

The build reads the keystore as a **JKS** keystore (that is what the setup workflow creates). If your file
is PKCS12 (`.p12`), convert it first on a computer:
`keytool -importkeystore -srckeystore old.p12 -srcstoretype PKCS12 -destkeystore release.jks -deststoretype JKS -srcalias <old-alias> -destalias gratis-release`.

Keep a safe backup of the keystore and its passwords somewhere private. **Never** put the keystore, its
base64 text or its passwords in this repository, in a commit, in an issue, or in a chat message.
