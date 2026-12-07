# R8 keep rules for the release build.
#
# The app reflects on three things R8 cannot see from the code alone:

# 1. ML Kit subject segmentation (the lock screen depth effect) loads its model
#    classes and the Play-services downloader by name.
-keep class com.google.mlkit.** { *; }
-keep class com.google.android.gms.internal.mlkit_vision_subject_segmentation.** { *; }
-dontwarn com.google.mlkit.**

# 2. Enums are written to SharedPreferences and JSON as their constant name and
#    read back with valueOf() (IconStyle, WidgetKind, WidgetSize, ClockFont,
#    LockWidget, AppRule, FocusRules.Trigger, Settings.Page). Renaming or
#    unboxing them would quietly reset every saved layout, icon style and
#    notification rule, so their names stay exactly as they are.
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
    <fields>;
}

# 3. Compose keeps annotations and generic signatures on its runtime classes.
-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod
