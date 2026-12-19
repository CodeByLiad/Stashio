# Stashio ProGuard / R8 rules. Add keep rules here only when a dependency needs them.

# SQLCipher loads its native library and calls back into these classes by name.
-keep class net.zetetic.** { *; }
