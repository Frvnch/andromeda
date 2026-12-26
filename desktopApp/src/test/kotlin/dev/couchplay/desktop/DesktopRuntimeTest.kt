package dev.couchplay.desktop

import kotlin.test.Test

class DesktopRuntimeTest {
    @Test
    fun loadsTablerIconsUsedByTheTopBar() {
        // The desktop dependency is compiled for Java 21, even when Kotlin targets 17.
        Class.forName("dev.seyfarth.tablericons.TablerIcons\$Outlined")
    }
}
