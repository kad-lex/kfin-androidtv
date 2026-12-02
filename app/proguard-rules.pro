-dontwarn org.commonmark.ext.gfm.strikethrough.Strikethrough

# KFIN: PopupMenuStyler and KeyProcessor restyle popup menus by reflecting
# into AppCompat internals - keep those member names or release builds crash
# with NoSuchMethodException on long-press menus
-keepclassmembers class androidx.appcompat.widget.PopupMenu { *; }
-keepclassmembers class androidx.appcompat.widget.MenuPopupHelper { *; }
-keepclassmembers class androidx.appcompat.widget.MenuPopupWindow { *; }
-keepclassmembers class androidx.appcompat.widget.ListPopupWindow { *; }
