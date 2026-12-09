# How to run the native build on GitHub — five lines

1. Put the contents of `project-native.zip` at the TOP of your repo (so `gratis-native/` and `.github/workflows/native.yml` sit next to the old `app/`), then commit and push.
2. Open the repo on GitHub, click the **Actions** tab, click **native** in the left list, then the **Run workflow** button on the right and confirm.
3. Wait for the green tick (about 5–10 minutes the first time), open the finished run, scroll to **Artifacts** and download **gratis-native-<number>**.
4. Unzip it and open **summary.txt** first: it says PASS or FAIL with the counts. The pictures are in **screenshots/** (home and drawer, light and dark); the APK is **app-debug.apk** if you want to install it.
5. If it failed, copy from `summary.txt` the line starting **first error:** plus the last lines under **--- last 25 lines ---**, and paste only that back to me.
