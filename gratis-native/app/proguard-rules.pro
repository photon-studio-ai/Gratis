# Gratis native - R8 rules for the release build.
#
# ROUND 14 (owner, 2026-12-28): the release build is now MINIFIED (isMinifyEnabled = true) because the
# owner asked for the video-preview reproduction on a RELEASE (minified) build. Nothing in the app uses
# reflection, so the libraries' own consumer rules cover Compose / AndroidX; these two lines only keep
# the original file names and line numbers in stack traces so the on-screen diagnostic box and logcat
# show a readable "at Class.method(File.kt:123)" instead of "SourceFile:0".
-keepattributes SourceFile,LineNumberTable
