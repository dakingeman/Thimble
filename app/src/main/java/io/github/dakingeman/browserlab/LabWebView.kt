package io.github.dakingeman.browserlab

import android.content.Context
import android.webkit.WebView
import kotlin.math.max

/** The page view, plus one thing a plain WebView keeps to itself: how far the page can really scroll. */
class LabWebView(context: Context) : WebView(context) {
    fun maxScrollX(): Int = max(0, computeHorizontalScrollRange() - width)
    fun maxScrollY(): Int = max(0, computeVerticalScrollRange() - height)
}
