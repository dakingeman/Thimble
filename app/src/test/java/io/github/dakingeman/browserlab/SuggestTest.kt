package io.github.dakingeman.browserlab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** R230: suggestions are mixed and ranked by what you most likely want (Emre, R229 "2. B"). */
class SuggestTest {
    private val now = 1_800_000_000_000L
    private val day = 86_400_000L
    private val obtainium = (1..4).map { Suggest.Page("https://github.com/ImranR98/Obtainium", "GitHub - ImranR98/Obtainium", now - it * day) }

    @Test fun aSiteYouVisitOftenBeatsTheEngine() {
        val r = Suggest.rank("ob", emptyList(), obtainium, listOf("obsidian", "obi wan"), now)
        assertEquals(Suggest.Kind.SITE, r[0].kind)
        assertEquals("https://github.com/ImranR98/Obtainium", r[0].fill)
    }
    @Test fun aWeakOnceVisitedMatchLosesToTheEngine() {
        val once = listOf(Suggest.Page("https://example.org/blog/obscure-notes", "Notes", now - 200 * day))
        val r = Suggest.rank("ob", emptyList(), once, listOf("obsidian"), now)
        assertEquals(Suggest.Kind.SEARCH, r[0].kind)
    }
    @Test fun anOpenTabIsOfferedInsteadOfTheSamePageAgain() {
        val r = Suggest.rank("gith", listOf(Suggest.OpenTab(2, "https://github.com/ImranR98/Obtainium", "GitHub - ImranR98/Obtainium")), obtainium, emptyList(), now)
        assertEquals(1, r.count { it.fill.contains("Obtainium") })
        assertEquals(Suggest.Kind.TAB, r[0].kind); assertEquals(2, r[0].tab)
    }
    @Test fun atMostFourAndNeverWhatYouTyped() {
        val r = Suggest.choose(Suggest.rank("vienna", emptyList(), emptyList(), listOf("vienna", "vienna weather", "vienna christmas markets", "vienna airport", "vienna zoo", "vienna u-bahn"), now), Suggest.MAX, "vienna")
        assertEquals(Suggest.MAX, r.size)
        assertTrue(r.none { it.fill == "vienna" })
    }
    @Test fun anAddressPushesSitesUp() {
        val r = Suggest.rank("github.com/im", emptyList(), obtainium, listOf("github.com/imranr98"), now)
        assertEquals(Suggest.Kind.SITE, r[0].kind)
    }
    @Test fun yourOwnPagesNeverCrowdOutTheEngine() {
        val many = obtainium + listOf(Suggest.Page("https://wiki.obtainium.imranr.dev/", "Home - Obtainium Wiki", now - day), Suggest.Page("https://github.com/ImranR98/Obtainium/releases/tag/v1.7.4", "Release v1.7.4 · ImranR98/Obtainium · GitHub", now - day))
        val r = Suggest.choose(Suggest.rank("ob", emptyList(), many, listOf("obsidian"), now), 3, "ob")
        assertEquals(3, r.size); assertEquals(Suggest.Kind.SITE, r[0].kind); assertEquals("obsidian", r[2].fill)
    }
    @Test fun theEnginesAnswerIsRead() {
        assertEquals(listOf("obsidian", "obi wan"), Suggest.parse("""["ob",["obsidian","obi wan"]]"""))
        assertEquals(emptyList<String>(), Suggest.parse("not json"))
    }
}
