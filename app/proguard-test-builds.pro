# The test builds (staging, Google Play testing) report their errors to the staging server (core ClientErrors). They
# are shrunk and optimised exactly like the release, so its R8 problems show here first, but not renamed and with
# file names and lines, so a reported stack trace reads without the build's mapping file.
-dontobfuscate
-keepattributes SourceFile,LineNumberTable
