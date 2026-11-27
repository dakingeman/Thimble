package io.github.dakingeman.browserlab

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.os.Build

/**
 * R166 (Emre's pick: B and C, "as polished and premium as possible, and also remain stable"):
 *  B · on a page with several app files (a GitHub release lists 30), Thimble picks the one for this device and offers it in
 *      one note. Nothing is drawn on the page itself, so zoom, screen shape and dark or light pages can't spoil it.
 *  C · a downloaded app is opened on the device before you install it, and the note says what installing will do:
 *      a new app, an update to the version you have, or (in plain words) why Android would refuse it.
 */
object ApkHelp {
    /** [version] and [abi] come from the file's row on the page (R169), when it names them. */
    class Item(val url: String, val name: String, val size: String, val version: String = "", val abi: String = "")

    /** The device's word in notes: "this Odin" on an AYN Odin, "this device" elsewhere. */
    fun deviceWord(): String = if (Build.MODEL.contains("Odin", true) || Build.MANUFACTURER.contains("AYN", true)) "this Odin" else "this device"

    private val abiTokens = linkedMapOf(          // longer names first, so "arm64" is never read as "arm"
        "arm64-v8a" to listOf("arm64-v8a", "arm64_v8a", "arm64", "aarch64", "armv8"),
        "armeabi-v7a" to listOf("armeabi-v7a", "armeabi_v7a", "armeabi", "armv7", "arm32", "v7a"),
        "x86_64" to listOf("x86_64", "x86-64", "amd64", "x64"),
        "x86" to listOf("x86", "i686", "i386"))
    private fun abiOf(name: String): String? {
        val n = name.lowercase()
        for ((abi, toks) in abiTokens) if (toks.any { n.contains(it) }) return abi
        return null
    }

    /**
     * R283 (Emre: a GitHub release offered the *root* build to his un-rooted Odin): every file is scored on what it is for,
     * not only its chip. Words in the name say "this build is for someone else" (root, Xposed, TV, a watch, unsigned, a test
     * or pre-release build) and push it down; a device that really is rooted, or really is a TV, keeps those builds.
     */
    private val forRoot = Regex("(?<![a-z])(root(ed)?|magisk|xposed|lsposed|zygisk|kernelsu|ksu|apatch|riru|module)(?![a-z])")
    private val notRoot = Regex("(?<![a-z])(no-?root|non-?root|unroot(ed)?|rootless)(?![a-z])")
    private val forTv = Regex("(?<![a-z])(tv|androidtv|android-tv|leanback|firetv)(?![a-z])")
    private val forWatch = Regex("(?<![a-z])(wear|wearos|automotive|androidauto)(?![a-z])")
    private val preRelease = Regex("(?<![a-z])(beta|alpha|nightly|canary|rc\\d*|pre|preview|dev|snapshot|unstable)(?![a-z])")
    private val unsigned = Regex("(?<![a-z])(unsigned|unaligned)(?![a-z])")
    private val testBuild = Regex("(?<![a-z])(debug|test|androidtest)(?![a-z])")
    /** Builds of one app that differ by taste, not by device: two of these side by side are a real choice. */
    private val flavours = Regex("(?<![a-z])(foss|fdroid|f-droid|gms|play|playstore|google|full|lite|mini|minimal|premium|pro|free|standard|nogms|huawei|hms|github)(?![a-z])")

    /** True when this device is rooted (an `su` that Android can find): root builds are then fine. Checked once. */
    val rooted: Boolean by lazy { listOf("/system/bin/su", "/system/xbin/su", "/sbin/su", "/system/sbin/su", "/vendor/bin/su", "/data/adb/magisk", "/data/adb/ksu").any { runCatching { java.io.File(it).exists() }.getOrDefault(false) } }
    @Volatile var isTv = false     // set by the screen at start (Android's leanback feature)

    /** What a file is for, in words for the log and the chooser: "root", "beta", "TV"… empty for a plain build. */
    fun tags(name: String): List<String> {
        val n = name.lowercase().substringBeforeLast('.')
        val t = ArrayList<String>()
        if (!notRoot.containsMatchIn(n) && forRoot.containsMatchIn(n)) t += "root"
        if (forTv.containsMatchIn(n)) t += "TV"
        if (forWatch.containsMatchIn(n)) t += "watch or car"
        if (preRelease.containsMatchIn(n)) t += "test release"
        if (unsigned.containsMatchIn(n)) t += "unsigned"
        if (testBuild.containsMatchIn(n)) t += "debug"
        return t
    }
    fun flavour(name: String): String? = flavours.find(name.lowercase().substringBeforeLast('.'))?.value

    /** A file's score for this device, or null when it can't run here at all. */
    fun score(i: Item, abis: List<String> = Build.SUPPORTED_ABIS.toList()): Double? {
        val n = i.name.lowercase()
        if (!(n.endsWith(".apk") || n.endsWith(".apks") || n.endsWith(".xapk") || n.endsWith(".apkm"))) return null
        val abi = abiOf(n) ?: i.abi.takeIf { it.isNotEmpty() }?.let { abiOf(it) }
        var s = when {
            abi == null -> 2.0
            abi == abis.firstOrNull() -> 3.0
            abi in abis -> 1.0
            else -> return null
        }
        val t = tags(i.name)
        if ("root" in t && !rooted) s -= 2.5
        if ("TV" in t && !isTv) s -= 2.5
        if ("watch or car" in t) s -= 2.5
        if ("unsigned" in t) s -= 2.0
        if ("debug" in t) s -= 1.5
        if ("test release" in t) s -= 0.5
        if (n.contains("fdroid") || n.contains("f-droid")) s -= 0.4
        if (n.endsWith(".apks") || n.endsWith(".xapk") || n.endsWith(".apkm")) s -= 0.6       // bundles need another installer
        return s
    }

    /**
     * The file for this device. [best] is set when one file clearly fits; otherwise [choices] holds the two to four that fit
     * equally well (a FOSS and a Play build, two chips Android can both run), so you choose instead of Thimble guessing.
     */
    class Pick(val best: Item?, val choices: List<Item>, val why: String)
    fun choose(items: List<Item>): Pick {
        val ranked = items.mapNotNull { i -> score(i)?.let { i to it } }.sortedByDescending { it.second }
        if (ranked.isEmpty()) return Pick(null, emptyList(), "no file for this device")
        val top = ranked[0].second
        val equal = ranked.filter { it.second >= top - 0.05 }.map { it.first }
        if (equal.size == 1) return Pick(equal[0], emptyList(), "clear")
        // the same build listed twice (a mirror, the same name) isn't a choice
        val distinct = equal.distinctBy { it.name.lowercase() }
        if (distinct.size == 1) return Pick(distinct[0], emptyList(), "clear")
        // R283 (Nightjar: "nightjar-6.3.3.apk" next to "nightjar.apk"): names that differ only by a version are one build
        // listed twice; the one that names its version wins
        fun stem(n: String) = n.lowercase().substringBeforeLast('.').replace(Regex("[-_. ]*v?\\d+(\\.\\d+)+"), "")
        if (distinct.map { stem(it.name) }.toSet().size == 1) return Pick(distinct.maxByOrNull { if (Regex("\\d+\\.\\d+").containsMatchIn(it.name)) 1 else 0 }, emptyList(), "one build, listed twice")
        // F-Droid lists the newest version first, every row the same build: the first one wins
        if (distinct.all { abiOf(it.name) == null && flavour(it.name) == null && tags(it.name).isEmpty() } && distinct.map { it.name.substringBefore('_') }.toSet().size == 1)
            return Pick(distinct[0], emptyList(), "newest of the same build")
        return Pick(null, distinct.take(4), "${distinct.size} fit equally")
    }

    /** The one clear file, or null (kept for callers that only want a sure pick). */
    fun pick(items: List<Item>): Item? = choose(items).best

    /**
     * "Obtainium 1.7.4". R169: on any code host's release (GitHub, Codeberg/Forgejo, Gitea: …/releases/download/<tag>/;
     * GitLab: …/-/releases/<tag>/…) the repository and the tag; elsewhere the page's app name and the version its row names
     * (F-Droid: "Termux 0.118.3"); failing both, the file's own name.
     */
    fun title(pageUrl: String?, item: Item, pageName: String = ""): String {
        val u = try { Uri.parse(item.url) } catch (_: Exception) { null }
        val seg = u?.pathSegments ?: emptyList()
        fun tidy(t: String) = t.removePrefix("v").removePrefix("V")
        val dl = seg.indexOf("download")
        if (dl >= 2 && seg[dl - 1] == "releases" && dl + 1 < seg.size - 1) return "${seg[dl - 2]} ${tidy(seg[dl + 1])}"
        val gl = seg.indexOf("-")
        if (gl >= 1 && seg.getOrNull(gl + 1) == "releases" && gl + 2 < seg.size) return "${seg[gl - 1]} ${tidy(seg[gl + 2])}"
        if (u?.host?.endsWith("github.com") == true && seg.size >= 2) return seg[1]
        // a long page name like "GitNex for Forgejo and Gitea" is cut to its app name, so the version still fits
        val name = pageName.trim().let { n -> if (n.length > 18 && n.indexOf(" for ") >= 3) n.substring(0, n.indexOf(" for ")) else n }
        if (name.isNotEmpty() && item.version.isNotEmpty()) return "$name ${tidy(item.version)}"
        // R169: "AuroraStore-4.8.4.apk", "NewPipe_v0.27.6.apk", "app-arm64-v8a-1.2.0-release.apk": the name and version in the file name
        val base = item.name.substringBeforeLast('.')
        Regex("^(.*?)[-_. ]+v?(\\d+(?:\\.\\d+)+)").find(base)?.let { m ->
            val app = m.groupValues[1].replace(Regex("[-_.]+"), " ").trim()
            val plain = app.isEmpty() || Regex("^(app|release|debug|universal|arm64 v8a|armeabi v7a|x86|x86 64)( .*)?$", RegexOption.IGNORE_CASE).matches(app)
            if (!plain) return "$app ${m.groupValues[2]}"
            if (name.isNotEmpty()) return "$name ${m.groupValues[2]}"
        }
        return item.name
    }

    /** What installing a downloaded app file would do. */
    class Check(val label: String, val version: String, val pkg: String, val icon: Bitmap?, val kind: Kind, val haveVersion: String)
    enum class Kind { NEW, UPDATE, SAME, OLDER, OTHER_MAKER }

    /** Reads the app file at [path] (a file Thimble can read). Null when it isn't a readable app. */
    fun check(c: Context, path: String): Check? {
        val pm = c.packageManager
        val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else @Suppress("DEPRECATION") PackageManager.GET_SIGNATURES
        val info = pm.getPackageArchiveInfo(path, flags) ?: return null
        val ai = info.applicationInfo ?: return null
        ai.sourceDir = path; ai.publicSourceDir = path
        val label = try { ai.loadLabel(pm).toString() } catch (_: Exception) { info.packageName }
        val icon = try { ai.loadIcon(pm)?.let { d -> Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888).also { b -> d.setBounds(0, 0, 96, 96); d.draw(Canvas(b)) } } } catch (_: Exception) { null }
        val have = try { pm.getPackageInfo(info.packageName, flags) } catch (_: Exception) { null }
        val ver = info.versionName ?: ""
        if (have == null) return Check(label, ver, info.packageName, icon, Kind.NEW, "")
        val mine = signers(info); val same = mine.isNotEmpty() && mine.any { it in signers(have) }   // a key that was rotated still counts
        val v = code(info); val hv = code(have)
        val kind = when { !same -> Kind.OTHER_MAKER; v > hv -> Kind.UPDATE; v == hv -> Kind.SAME; else -> Kind.OLDER }
        return Check(label, ver, info.packageName, icon, kind, have.versionName ?: "")
    }
    private fun code(p: PackageInfo): Long = if (Build.VERSION.SDK_INT >= 28) p.longVersionCode else @Suppress("DEPRECATION") p.versionCode.toLong()
    private fun signers(p: PackageInfo): Set<String> {
        val sigs = if (Build.VERSION.SDK_INT >= 28) p.signingInfo?.let { s -> if (s.hasMultipleSigners()) s.apkContentsSigners else s.signingCertificateHistory } else @Suppress("DEPRECATION") p.signatures
        return sigs?.map { it.toCharsString() }?.toSet() ?: emptySet()
    }
}
