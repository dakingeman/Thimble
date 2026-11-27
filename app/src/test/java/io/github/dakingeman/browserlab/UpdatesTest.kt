package io.github.dakingeman.browserlab

import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class UpdatesTest {
    @Test fun versionsCompare() {
        assertTrue(Updates.newer("1.0", "1.1"))
        assertTrue(Updates.newer("1.0", "v1.0.1"))
        assertTrue(Updates.newer("1.9", "1.10"))
        assertFalse(Updates.newer("1.1", "1.1"))
        assertFalse(Updates.newer("1.2", "1.1.9"))
        assertFalse("previews never ask", Updates.newer("Preview 4", "1.1"))
        assertFalse("lab builds never ask", Updates.newer("lab 459", "1.1"))
        assertFalse(Updates.newer("1.0", "nightly"))
    }

    @Test fun onceADayAndLaterWaits() {
        val h = 60L * 60 * 1000
        assertTrue(Updates.due(0L, 5L))
        assertFalse(Updates.due(1000L, 1000L + 2 * h))
        assertTrue(Updates.due(1000L, 1000L + 21 * h))
        assertTrue("clock went back", Updates.due(10 * h, h))
        assertTrue(Updates.offer("1.1", "", 0L, 5L))
        assertFalse(Updates.offer("1.1", "1.1", 0L, 24 * h))
        assertTrue(Updates.offer("1.1", "1.1", 0L, 73 * h))
        assertTrue("a newer one shows at once", Updates.offer("1.2", "1.1", 0L, h))
    }

    @Test fun readsGitHubsAnswer() {
        val json = """{"tag_name":"v1.1","html_url":"https://github.com/dakingeman/thimble/releases/tag/v1.1","draft":false,"prerelease":false,
            "assets":[{"name":"thimble-1.1.apk","size":24123456,"browser_download_url":"https://github.com/x/thimble-1.1.apk"},
                      {"name":"SHA256SUMS.txt","size":90,"browser_download_url":"https://github.com/x/SHA256SUMS.txt"}]}"""
        val r = Updates.read(json)!!
        assertEquals("1.1", r.version)
        assertEquals(1, r.files.size)
        assertEquals("24.1 MB", r.files[0].size)
        assertNull("pre-releases are not offered", Updates.read(json.replace("\"prerelease\":false", "\"prerelease\":true")))
        assertNull("no app file, nothing to offer", Updates.read("""{"tag_name":"v1.1","assets":[]}"""))
        assertNull(Updates.read("not json"))
    }

    @Test fun crashReportKeepsNothingPersonal() {
        val r = CrashNote.report("1.0", "13", "AYN Odin2 Portal", "2026-11-25 09:00 UTC",
            "java.lang.IllegalStateException: failed at https://example.com/secret?x=1 in /storage/emulated/0/Download/a.apk for me@mail.com\n\tat a.b(C.kt:1)")
        assertTrue(r.startsWith("Thimble 1.0 · Android 13 · AYN Odin2 Portal"))
        assertFalse(r.contains("example.com")); assertFalse(r.contains("Download/a.apk")); assertFalse(r.contains("me@mail.com"))
        assertTrue(r.contains("<address>")); assertTrue(r.contains("at a.b(C.kt:1)"))
        assertTrue(CrashNote.report("1", "13", "x", "t", "y".repeat(20000)).length <= 6000)
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class GuardRailsTest {
    @Test fun signInPagesStayPut() {
        for (u in listOf("https://github.com/login/oauth/authorize?client_id=x", "https://github.com/login", "https://accounts.google.com/o/oauth2/v2/auth?x=1",
            "https://login.microsoftonline.com/common/oauth2/authorize", "https://discord.com/oauth2/authorize?x", "https://www.reddit.com/login/",
            "https://example.com/auth/callback", "https://sso.example.org/", "https://github.com/session"))
            assertTrue(u, Groups.signIn(u))
        for (u in listOf("https://github.com/ImranR98/Obtainium/releases", "https://github.com/authors", "https://www.youtube.com/watch?v=x",
            "https://en.wikipedia.org/wiki/Authorization", "https://github.com/dakingeman/thimble/issues/new"))
            assertFalse(u, Groups.signIn(u))
    }

    @Test fun issueAddressFitsAndKeepsNothingPersonal() {
        val r = CrashNote.report("1.0", "13", "AYN Odin2 Portal", "t", "java.lang.IllegalStateException: at https://x.com/secret\n" + "\tat a.b(C.kt:1)\n".repeat(800))
        val u = CrashNote.issueUrl("dakingeman/thimble", r)
        assertTrue(u.startsWith("https://github.com/dakingeman/thimble/issues/new?title=Crash%3A%20IllegalStateException&body="))
        assertTrue(u.length <= 7500); assertFalse(u.contains("x.com"))
    }
}
