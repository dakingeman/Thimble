package io.github.dakingeman.browserlab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** R236 groundwork: sites that always open in a group. */
class GroupsTest {
    private fun two(): List<Groups.Group> {
        val watch = Groups.Group("g1", "Watch", "tv"); val music = Groups.Group("g2", "Music", "music")
        val all = listOf(watch, music)
        Groups.always("youtube.com", watch, all); Groups.always("https://music.youtube.com/watch?v=1", music, all)
        return all
    }

    @Test fun aSiteTakesItsMobileAndOtherParts() {
        val g = two()
        assertEquals("Watch", Groups.route("https://m.youtube.com/watch?v=OhDhoB7sVTc", g)?.name)
        assertEquals("Watch", Groups.route("https://www.youtube.com/", g)?.name)
        assertNull(Groups.route("https://notyoutube.com/", g))
    }

    @Test fun theLongerRuleWins() { assertEquals("Music", Groups.route("https://music.youtube.com/playlist", two())?.name) }

    @Test fun aSiteLivesInOneGroup() {
        val g = two(); Groups.always("youtube.com", g[1], g)
        assertTrue(g[0].sites.isEmpty()); assertEquals("Music", Groups.route("https://youtube.com/", g)?.name)
    }

    @Test fun readyNamesBringTheirIcon() {
        assertEquals("tv", Groups.iconFor("watch")); assertEquals("gamepad-2", Groups.iconFor("Emulation"))
        assertEquals(37, Groups.ICONS.sumOf { it.second.size })
        Groups.READY.forEach { (_, i) -> assertTrue(i, Groups.ICONS.any { i in it.second }) }
    }

    @Test fun savedAndReadBack() {
        val back = Groups.load(Groups.save(two()))
        assertEquals(listOf("Watch", "Music"), back.map { it.name }); assertEquals(listOf("youtube.com"), back[0].sites)
    }

    @Test fun everyGroupHasItsOwnId() {
        val a = Groups.Group("g5", "Watch", "tv"); val b = Groups.Group("g5", "Games", "gamepad-2")
        val back = Groups.load(Groups.save(mutableListOf(a, b)))
        assertEquals(2, back.map { it.id }.toSet().size)
        assertEquals("g6", Groups.freshId(listOf(a), 5L))
    }

    // R309: a part of a site (a repo, a subreddit, a channel) as its own rule
    @Test fun aPartOfASiteIsItsOwnRule() {
        assertEquals("github.com/ImranR98/Obtainium", Groups.rule("github.com/ImranR98/Obtainium/"))
        assertEquals("github.com", Groups.rule("https://www.github.com/ImranR98/Obtainium"))      // a full address keeps its site
        val apps = Groups.Group("a", "Apps", "package", mutableListOf("github.com/ImranR98/Obtainium"))
        val tech = Groups.Group("t", "Tech", "code", mutableListOf("github.com"))
        val gs = listOf(apps, tech)
        assertEquals(apps, Groups.route("https://github.com/imranr98/obtainium/releases", gs))
        assertEquals(apps, Groups.route("https://github.com/ImranR98/Obtainium", gs))
        assertEquals(tech, Groups.route("https://github.com/ImranR98/ObtainiumX", gs))          // not a part of it: the whole site
        assertEquals(tech, Groups.route("https://github.com/explore", gs))
    }
    // R312: the smaller choice is the page itself, on every site alike; a front page has none
    @Test fun theSmallerChoiceIsThePage() {
        assertEquals("github.com/ImranR98/Obtainium/issues/12" to Groups.PAGE, Groups.part("https://github.com/ImranR98/Obtainium/issues/12?x=1"))
        assertEquals("en.wikipedia.org/wiki/Thimble" to Groups.PAGE, Groups.part("https://en.m.wikipedia.org/wiki/Thimble#History".replace("en.m.", "en.")))
        assertEquals("youtube.com/watch/dQw4w9WgXcQ" to Groups.PAGE, Groups.part("https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=42"))
        assertEquals("youtube.com/watch/dQw4w9WgXcQ" to Groups.PAGE, Groups.part("https://youtu.be/dQw4w9WgXcQ"))
        assertEquals("example.com/a/b" to Groups.PAGE, Groups.part("https://example.com/a/b/?ref=1"))
        assertEquals(null, Groups.part("https://www.youtube.com/"))
        assertEquals(null, Groups.part("https://en.wikipedia.org"))
    }
    @Test fun oneVideoInOneGroupTheRestOfYouTubeInAnother() {
        val fav = Groups.Group("f", "Favourites", "star", mutableListOf("youtube.com/watch/dQw4w9WgXcQ"))
        val watch = Groups.Group("w", "Watch", "tv", mutableListOf("youtube.com"))
        val gs = listOf(fav, watch)
        assertEquals(fav, Groups.route("https://www.youtube.com/watch?v=dQw4w9WgXcQ", gs))
        assertEquals(fav, Groups.route("https://youtu.be/dQw4w9WgXcQ?t=10", gs))           // the same video, linked another way
        assertEquals(fav, Groups.route("https://m.youtube.com/watch?list=PL1&v=dQw4w9WgXcQ", gs))
        assertEquals(watch, Groups.route("https://www.youtube.com/watch?v=other", gs))
        assertEquals(watch, Groups.route("https://www.youtube.com/@RetroGameCorps", gs))
        assertEquals("youtube.com/watch/dQw4w9WgXcQ", Groups.rule("youtu.be/dQw4w9WgXcQ"))     // typed, too
        assertEquals("youtube.com/watch/dQw4w9WgXcQ", Groups.rule("youtube.com/watch?v=dQw4w9WgXcQ"))
    }
    // R317: rules read as sites in lists, never whole addresses
    @Test fun rulesReadAsSites() {
        assertEquals("github.com", Groups.said("github.com"))
        assertEquals("github.com \u203a Obtainium", Groups.said("github.com/ImranR98/Obtainium"))
        assertEquals("youtube.com \u203a a video", Groups.said("youtube.com/watch/dQw4w9WgXcQ"))
        assertEquals("en.wikipedia.org \u203a Thimble", Groups.said("en.wikipedia.org/wiki/Thimble"))
    }
}
