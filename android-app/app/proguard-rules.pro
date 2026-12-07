# 保留桌面小工具、鬧鐘接收器、前景播放服務與 MediaStyle 相關類別
-keep class tw.health20.jarvisbriefing.widget.** { *; }
-keep class tw.health20.jarvisbriefing.alarm.** { *; }
-keep class tw.health20.jarvisbriefing.service.** { *; }
-keep class androidx.media.** { *; }
-keep class android.support.v4.media.** { *; }
-dontwarn androidx.media.**
