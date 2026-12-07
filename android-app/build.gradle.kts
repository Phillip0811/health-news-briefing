// 根專案 Gradle 外掛版本宣告（統一管理 AGP 與 Kotlin 2.0 Compose 外掛）
plugins {
    id("com.android.application") version "8.5.2" apply false
    id("org.jetbrains.kotlin.android") version "2.0.21" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.0.21" apply false
}
