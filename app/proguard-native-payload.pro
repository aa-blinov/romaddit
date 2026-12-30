-dontobfuscate
-keep class dev.romaddit.mod.RomadditRuntime { public static *; }
-keep class dev.romaddit.mod.RomadditPrefs { public static *; }
-keep class dev.romaddit.mod.HostSymbols { public static *; }
-keep class dev.romaddit.mod.SettingsDialog { *; }
-keep class dev.romaddit.mod.TelemetryInterceptor { *; }
# Never rename or rewrite kotlin.* members because host Reddit DEXs provide kotlin.* at runtime.
# ApkPatcher.selectReachablePayloadClasses still prunes unreachable or host-provided kotlin.* classes.
-keep,allowshrinking class kotlin.** { *; }
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn sun.misc.Unsafe
-dontnote **
