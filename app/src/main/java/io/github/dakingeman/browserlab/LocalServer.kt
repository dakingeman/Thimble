package io.github.dakingeman.browserlab

import android.content.res.AssetManager
import java.net.InetAddress
import java.net.ServerSocket
import kotlin.concurrent.thread

/**
 * Serves the practice page from the app itself at http://127.0.0.1, only to this phone. Firefox's engine doesn't run
 * add-on scripts on the app's own built-in files, so the practice page is handed over like a normal website.
 */
object LocalServer {
    /** R279 (I4): Pure black. Thimble's own pages are served in the same black look: their grounds black, cards one step up. */
    @Volatile var black = false
    private val blackSwaps = listOf("#16171B" to "#000000", "#1E2024" to "#000000", "#272A2F" to "#1C1D20", "#32353C" to "#292A2D", "#1F2125" to "#101114")
    private fun inBlack(b: ByteArray): ByteArray { var t = String(b, Charsets.UTF_8); for ((a, z) in blackSwaps) t = t.replace(a, z, ignoreCase = true); return t.toByteArray(Charsets.UTF_8) }
    @Volatile var port = 0
        private set
    /** R186: small pictures made by the app for its own pages (the search engine's icon, a button badge), by file name. */
    val pics = java.util.concurrent.ConcurrentHashMap<String, ByteArray>()
    /** R231: articles for reader view (reader-<id>.json), made by the app from the page. Only the last few are kept. */
    val articles = object : LinkedHashMap<String, String>() { override fun removeEldestEntry(e: MutableMap.MutableEntry<String, String>?) = size > 8 }
    /** R231: where you were in each article and how you like to read (columns, text sizes); kept on the device by the app. */
    @Volatile var readerPrefs: android.content.SharedPreferences? = null
    /** R308: Thread the needle keeps its best scores here (the page's own storage would be lost: the port changes each start). */
    @Volatile var gamePrefs: android.content.SharedPreferences? = null
    /** R308: the game asks for one of the app's own sounds by name (Sounds.Cue). */
    @Volatile var onSound: ((String) -> Unit)? = null
    /** R231: the article page behind a reader view address, for the address bar, saved tabs and "Back to the page". */
    fun realUrl(u: String?): String? = if (u != null && u.startsWith("http://127.0.0.1:") && u.contains("/reader.html")) android.net.Uri.parse(u).getQueryParameter("u") ?: u else u
    fun isReader(u: String?) = u != null && u.startsWith("http://127.0.0.1:") && u.contains("/reader.html")

    fun start(assets: AssetManager) {
        if (port != 0) return
        val server = ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"))
        port = server.localPort
        thread(isDaemon = true, name = "lab-server") {
            while (true) {
                val s = try { server.accept() } catch (_: Exception) { break }
                thread(isDaemon = true) {
                    s.use { c ->
                        try {
                            val line = c.getInputStream().bufferedReader().readLine() ?: return@use
                            val target = line.split(" ").getOrNull(1) ?: "/"
                            val path = target.substringBefore('?').trimStart('/').ifEmpty { "home.html" }
                            // R231: reader view's article, and its "remember my place" call
                            if (path.matches(Regex("reader-[0-9]+\\.json")) || path == "rpos") { reader(path, target, c.getOutputStream()); return@use }
                            if (path == "snd") { android.net.Uri.parse("http://x$target").getQueryParameter("c")?.let { onSound?.invoke(it) }
                                c.getOutputStream().apply { write("HTTP/1.1 204 No Content\r\nConnection: close\r\n\r\n".toByteArray()); flush() }; return@use }
                            if (path == "game") { game(target, c.getOutputStream()); return@use }
                            val ok = path.matches(Regex("[a-z0-9_.-]+\\.html"))
                            val body = (if (ok) try { assets.open(path).readBytes() } catch (_: Exception) { null } else null)?.let { if (black) inBlack(it) else it }
                            val out = c.getOutputStream()
                            // R211: ico-<site>.png is that site's icon as Thimble shows it (readable on a dark card), for the start page
                            val pic = if (path.matches(Regex("pic-[a-z0-9]+\\.png"))) pics[path]
                                else if (path.matches(Regex("ico-[a-z0-9.-]+\\.png"))) SiteIcons.png(path.removePrefix("ico-").removeSuffix(".png")) else null
                            if (pic != null) { out.write("HTTP/1.1 200 OK\r\nContent-Type: image/png\r\nContent-Length: ${pic.size}\r\nCache-Control: no-store\r\nConnection: close\r\n\r\n".toByteArray()); out.write(pic); out.flush(); return@use }
                            if (body == null) out.write("HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
                            else {
                                out.write("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${body.size}\r\nCache-Control: no-store\r\nConnection: close\r\n\r\n".toByteArray())
                                out.write(body)
                            }
                            out.flush()
                        } catch (_: Exception) { }
                    }
                }
            }
        }
    }

    private fun reader(path: String, target: String, out: java.io.OutputStream) {
        val q = android.net.Uri.parse("http://x$target")
        val p = readerPrefs
        if (path == "rpos") {
            val u = q.getQueryParameter("u") ?: ""; val f = q.getQueryParameter("f")?.toFloatOrNull()
            p?.edit()?.apply { if (u.isNotEmpty() && f != null) putFloat("pos:" + LinkKey.same(u).take(300), f)
                q.getQueryParameter("c")?.toIntOrNull()?.let { putInt("cols", it) }; q.getQueryParameter("s1")?.toIntOrNull()?.let { putInt("s1", it) }; q.getQueryParameter("s2")?.toIntOrNull()?.let { putInt("s2", it) } }?.apply()
            out.write("HTTP/1.1 204 No Content\r\nConnection: close\r\n\r\n".toByteArray()); out.flush(); return
        }
        val raw = synchronized(articles) { articles[path.removePrefix("reader-").removeSuffix(".json")] }
        val body = (raw?.let { r -> try { org.json.JSONObject(r).apply {
            val u = optString("u"); if (p != null) { put("pos", p.getFloat("pos:" + LinkKey.same(u).take(300), 0f).toDouble()); put("cols", p.getInt("cols", 2)); put("s1", p.getInt("s1", 2)); put("s2", p.getInt("s2", 1)) }
        }.toString() } catch (_: Exception) { null } } ?: "{\"ok\":0}").toByteArray()
        out.write("HTTP/1.1 200 OK\r\nContent-Type: application/json; charset=utf-8\r\nContent-Length: ${body.size}\r\nCache-Control: no-store\r\nConnection: close\r\n\r\n".toByteArray()); out.write(body); out.flush()
    }

    /** R308: /game?k=A gives the best five and whether the tip was seen; &save=N adds a score; &tip=1 marks the tip as seen. */
    private fun game(target: String, out: java.io.OutputStream) {
        val q = android.net.Uri.parse("http://x$target"); val p = gamePrefs
        val k = (q.getQueryParameter("k") ?: "A").take(4); val key = "scores:$k"
        val list = try { org.json.JSONArray(p?.getString(key, "[]") ?: "[]") } catch (_: Exception) { org.json.JSONArray() }
        q.getQueryParameter("save")?.toIntOrNull()?.takeIf { it > 0 }?.let { n ->
            val all = (0 until list.length()).map { list.getJSONObject(it) } + org.json.JSONObject().put("s", n).put("t", System.currentTimeMillis())
            val top = org.json.JSONArray(); all.sortedWith(compareByDescending<org.json.JSONObject> { it.optInt("s") }.thenBy { it.optLong("t") }).take(5).forEach { top.put(it) }
            p?.edit()?.putString(key, top.toString())?.apply()
            while (list.length() > 0) list.remove(0); for (i in 0 until top.length()) list.put(top.get(i)) }
        if (q.getQueryParameter("tip") == "1") p?.edit()?.putBoolean("tip", true)?.apply()
        val body = org.json.JSONObject().put("scores", list).put("tip", p?.getBoolean("tip", false) ?: false).put("now", System.currentTimeMillis()).toString().toByteArray()
        out.write("HTTP/1.1 200 OK\r\nContent-Type: application/json; charset=utf-8\r\nContent-Length: ${body.size}\r\nCache-Control: no-store\r\nConnection: close\r\n\r\n".toByteArray()); out.write(body); out.flush()
    }

    /** The practice page (steering tests). */
    val home get() = "http://127.0.0.1:$port/home.html"
    /** Thimble's start page. */
    val start get() = "http://127.0.0.1:$port/start.html"
}
