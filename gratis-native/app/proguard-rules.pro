# Gratis native - R8 rules for the release build (isMinifyEnabled = true since round 14).
#
# Nothing in the app uses reflection, so the libraries' own consumer rules cover Compose / AndroidX; this
# line only keeps the original file names and line numbers in stack traces, so a crash report shows
# "at Class.method(File.kt:123)" instead of "SourceFile:0".
-keepattributes SourceFile,LineNumberTable
