# ---- R8 / ProGuard 规则 ----

# 保留行号与注解，便于崩溃栈定位、反射读取
-keepattributes *Annotation*,Signature,SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Shizuku：通过反射与 AIDL 跨进程，类名/方法名不能被混淆
-keep class rikka.shizuku.** { *; }
-keep class moe.shizuku.** { *; }
-keep class com.chuanhzi.whizuku.** { *; }
-dontwarn rikka.shizuku.**
-dontwarn moe.shizuku.**

# 腕启小组件协议：AIDL Stub/Proxy 与 binder 回调按固定 transaction 调用
-keep class com.exefuer.wearlauncher.widgetapi.** { *; }

# cnwearoverlay 运行时：字节码插桩后由生成的调用点直接引用
-keep class cc.star0.wear.lib.cnwearoverlay.runtime.** { *; }

# NanoHTTPD 由应用继承，保留其公开/受保护成员
-keep class fi.iki.elonen.NanoHTTPD { *; }
-keepclassmembers class fi.iki.elonen.NanoHTTPD$* { *; }
