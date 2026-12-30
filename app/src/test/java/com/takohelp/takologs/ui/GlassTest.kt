package com.takohelp.takologs.ui

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Test
import org.junit.runner.RunWith

/** Captures des écrans principaux en verre (thème Camel clair, comme les captures de l'app iPhone). */
@RunWith(AndroidJUnit4::class)
class GlassTest : DemoTest() {
    @Test fun mainScreens() = launch { sc ->
        shot("glass-home")
        tap("Substances"); shot("glass-substances")
        open(sc, "substance/caffeine"); shot("glass-substance")
        tap("Logs"); shot("glass-logs")
        tap("Plus"); shot("glass-more")
    }
}
