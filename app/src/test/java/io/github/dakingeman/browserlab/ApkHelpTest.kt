package io.github.dakingeman.browserlab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowBuild

/** R169: the APK helper names and picks the right file on every kind of site people get Android apps from. */
@RunWith(RobolectricTestRunner::class)
class ApkHelpTest {
    private fun item(u: String, v: String = "", a: String = "") = ApkHelp.Item(u, u.substringAfterLast('/'), "", v, a)

    @Test fun titles() {
        assertEquals("Obtainium 1.7.4", ApkHelp.title("", item("https://github.com/ImranR98/Obtainium/releases/download/v1.7.4/app-arm64-v8a-release.apk")))
        assertEquals("Fennec 133.0", ApkHelp.title("", item("https://codeberg.org/mozilla/Fennec/releases/download/v133.0/fennec.apk")))
        assertEquals("AuroraStore 4.6.1", ApkHelp.title("", item("https://gitlab.com/AuroraOSS/AuroraStore/-/releases/4.6.1/downloads/AuroraStore.apk")))
        assertEquals("GitNex 15.1.0", ApkHelp.title("", item("https://f-droid.org/repo/org.mian.gitnex_1510.apk", v = "15.1.0"), "GitNex for Forgejo and Gitea"))
        assertEquals("Termux 0.118.3", ApkHelp.title("", item("https://f-droid.org/repo/com.termux_1002.apk", v = "0.118.3"), "Termux"))
        assertEquals("AuroraStore 4.8.4", ApkHelp.title("", item("https://auroraoss.com/downloads/AuroraStore-4.8.4.apk")))
        assertEquals("NewPipe 0.27.6", ApkHelp.title("", item("https://example.org/NewPipe_v0.27.6.apk")))
        assertEquals("Seal 1.13.1", ApkHelp.title("", item("https://example.org/app-arm64-v8a-1.13.1-release.apk"), "Seal"))
        assertEquals("app.apk", ApkHelp.title("", item("https://example.com/files/app.apk")))
    }

    @Test fun picksByChipEvenWhenOnlyTheRowNamesIt() {
        ShadowBuild.setSupportedAbis(arrayOf("arm64-v8a", "armeabi-v7a"))
        val x86 = item("https://f-droid.org/repo/a_3.apk", a = "x86_64"); val arm = item("https://f-droid.org/repo/a_2.apk", a = "arm64-v8a")
        assertEquals(arm.url, ApkHelp.pick(listOf(x86, arm))?.url)
        // a file for every chip next to one for this chip: this chip's wins
        assertEquals("https://x.org/a-arm64-v8a.apk", ApkHelp.pick(listOf(item("https://x.org/a-universal.apk"), item("https://x.org/a-arm64-v8a.apk")))?.url)
        // the newest of several universal files comes first on F-Droid, and stays first
        assertEquals("https://f-droid.org/repo/t_9.apk", ApkHelp.pick(listOf(item("https://f-droid.org/repo/t_9.apk"), item("https://f-droid.org/repo/t_8.apk")))?.url)
        // a debug build loses to the real one
        assertEquals("https://x.org/app-release.apk", ApkHelp.pick(listOf(item("https://x.org/app-debug.apk"), item("https://x.org/app-release.apk")))?.url)
    }

    /** R283 (Emre: a GitHub release offered the root build to his un-rooted Odin): builds for someone else lose. */
    @Test fun buildsForSomeoneElseLose() {
        ShadowBuild.setSupportedAbis(arrayOf("arm64-v8a", "armeabi-v7a"))
        fun best(vararg n: String) = ApkHelp.pick(n.map { item("https://github.com/o/r/releases/download/v1/$it") })?.name
        assertEquals("app-arm64-v8a-release.apk", best("app-arm64-v8a-root-release.apk", "app-arm64-v8a-release.apk"))
        assertEquals("App-v2.1.apk", best("App-v2.1-Magisk-module.apk", "App-v2.1.apk"))
        assertEquals("App-rootless.apk", best("App-root.apk", "App-rootless.apk"))
        assertEquals("app-release.apk", best("app-tv-release.apk", "app-release.apk"))
        assertEquals("app-release.apk", best("app-wear-release.apk", "app-release.apk"))
        assertEquals("app-1.4.apk", best("app-1.5-beta.apk", "app-1.4.apk"))
        assertEquals("app-signed.apk", best("app-unsigned.apk", "app-signed.apk"))
        // names that only look like a tag stay plain
        assertEquals(emptyList<String>(), ApkHelp.tags("SpeedTest-Pro.apk").filter { it == "debug" })
        assertEquals(emptyList<String>(), ApkHelp.tags("Autotagger.apk"))
    }

    @Test fun equalBuildsBecomeAChoice() {
        ShadowBuild.setSupportedAbis(arrayOf("arm64-v8a", "armeabi-v7a"))
        val c = ApkHelp.choose(listOf(item("https://x.org/app-foss-arm64-v8a.apk"), item("https://x.org/app-gms-arm64-v8a.apk"), item("https://x.org/app-foss-x86.apk")))
        assertNull(c.best)
        assertEquals(listOf("app-foss-arm64-v8a.apk", "app-gms-arm64-v8a.apk"), c.choices.map { it.name })
        // Emre's Nightjar release: the root build, the versioned build and the same build without a version -> the versioned one
        assertEquals("nightjar-6.3.3.apk", ApkHelp.pick(listOf(item("https://github.com/RamazanKara/nightjar/releases/download/v6.3.3/nightjar-6.3.3-root.apk"), item("https://github.com/RamazanKara/nightjar/releases/download/v6.3.3/nightjar-6.3.3.apk"), item("https://github.com/RamazanKara/nightjar/releases/download/v6.3.3/nightjar.apk")))?.name)
        // the same file twice (two links to it) is no choice
        assertEquals("a.apk", ApkHelp.choose(listOf(item("https://x.org/1/a.apk"), item("https://x.org/2/a.apk"))).best?.name)
    }
}
