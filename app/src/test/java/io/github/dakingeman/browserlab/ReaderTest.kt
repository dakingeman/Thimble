package io.github.dakingeman.browserlab

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** R231: reader view's pieces are where they must be, and the article is cleaned before it's shown. */
class ReaderTest {
    private val assets = File("src/main/assets")
    @Test fun readabilityRunsBeforeTheContentScript() {
        val m = File(assets, "labext/manifest.json").readText()
        assertTrue(m.indexOf("Readability.js") in 0 until m.indexOf("content.js"))
        assertTrue(File(assets, "licenses/readability-Apache-2.0.txt").readText().contains("Apache License"))
    }
    @Test fun theArticleIsCleanedWhereNothingRuns() {
        val r = File(assets, "reader.html").readText()
        assertTrue(r.contains("new DOMParser().parseFromString"))
        assertTrue(r.contains("script,style,iframe"))
        assertTrue("on… handlers are removed", r.contains("/^on/i.test(at.name)"))
        assertTrue("no innerHTML for the article", !r.contains("body.innerHTML = a.html"))
    }
    @Test fun readerSizesStayOnTheGrid() {
        val r = File(assets, "reader.html").readText()
        Regex("font-size: ([0-9]+)px").findAll(r).forEach { assertTrue("${it.value} is on the 4 grid or a rulebook size", it.groupValues[1].toInt() in setOf(12, 14, 16, 20, 24)) }
    }
}
