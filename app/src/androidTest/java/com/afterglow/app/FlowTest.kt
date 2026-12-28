package com.afterglow.app

import android.app.UiAutomation
import android.graphics.Bitmap
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import com.afterglow.app.data.Importer
import com.afterglow.app.web.WebPool
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * End-to-end run on a device: import a large synthetic export, then use every main screen the way a person
 * would — flings, fast-scroll drags, opening posts, chats, photos, stories. Records frame timing for each
 * scroll and screenshots of each screen to /data/local/tmp/ag for review.
 */
@RunWith(AndroidJUnit4::class)
class FlowTest {
    @get:Rule val compose = createEmptyComposeRule()

    private val inst = InstrumentationRegistry.getInstrumentation()
    private val ui: UiAutomation get() = inst.uiAutomation
    private val device = UiDevice.getInstance(inst)
    private val report = StringBuilder()
    private val pkg = "com.afterglow.app"

    private fun shell(cmd: String): String {
        val pfd = ui.executeShellCommand(cmd)
        return ParcelFileDescriptor.AutoCloseInputStream(pfd).use { it.readBytes().decodeToString() }
    }

    /** Results go to the app's external files folder; CI pulls it with adb after the run. */
    private val outDir: File by lazy { File(inst.targetContext.getExternalFilesDir(null), "ag").apply { deleteRecursively(); mkdirs() } }

    private fun writeOut(name: String, bytes: ByteArray) {
        File(outDir, name).writeBytes(bytes)
        if (name != "report.txt") File(outDir, "report.txt").writeText(report.toString())
    }

    private fun shot(name: String) {
        dismissSystemDialogs()
        inst.waitForIdleSync()
        SystemClock.sleep(350)
        val b: Bitmap = ui.takeScreenshot() ?: return
        val out = ByteArrayOutputStream()
        Bitmap.createScaledBitmap(b, b.width / 2, b.height / 2, true).compress(Bitmap.CompressFormat.PNG, 100, out)
        writeOut("$name.png", out.toByteArray())
    }

    // Per-frame durations straight from the app window (FrameMetrics), in milliseconds.
    private val frames = java.util.Collections.synchronizedList(ArrayList<Double>())
    /** UI-thread share of each frame (input + animation + layout + draw + sync): what our code controls. */
    private val uiFrames = java.util.Collections.synchronizedList(ArrayList<Double>())
    private var scenarioRef: ActivityScenario<MainActivity>? = null
    private val frameListener = android.view.Window.OnFrameMetricsAvailableListener { _, m, _ ->
        if (m.getMetric(android.view.FrameMetrics.FIRST_DRAW_FRAME) == 0L) {
            frames += m.getMetric(android.view.FrameMetrics.TOTAL_DURATION) / 1_000_000.0
            val ui = listOf(android.view.FrameMetrics.INPUT_HANDLING_DURATION, android.view.FrameMetrics.ANIMATION_DURATION,
                android.view.FrameMetrics.LAYOUT_MEASURE_DURATION, android.view.FrameMetrics.DRAW_DURATION, android.view.FrameMetrics.SYNC_DURATION)
                .sumOf { m.getMetric(it) }
            uiFrames += ui / 1_000_000.0
        }
    }
    private val frameThread = android.os.HandlerThread("frames").apply { start() }

    private fun gfxReset() { dismissSystemDialogs(); frames.clear(); uiFrames.clear() }

    /** Frame stats since the last reset: count, share over 16.7 ms / 33 ms, and percentiles. */
    private fun gfx(label: String) {
        SystemClock.sleep(300)
        val f = synchronized(frames) { frames.sorted() }
        fun pct(p: Double) = if (f.isEmpty()) 0.0 else f[((f.size - 1) * p).toInt()]
        val over16 = f.count { it > 16.7 } * 100.0 / f.size.coerceAtLeast(1)
        val over33 = f.count { it > 33.4 } * 100.0 / f.size.coerceAtLeast(1)
        note("$label: frames=${f.size} total(p50=${"%.1f".format(pct(0.5))} p90=${"%.1f".format(pct(0.9))} p99=${"%.1f".format(pct(0.99))}) >16ms=${"%.0f".format(over16)}%")
        val u = synchronized(uiFrames) { uiFrames.sorted() }
        fun upct(p: Double) = if (u.isEmpty()) 0.0 else u[((u.size - 1) * p).toInt()]
        note("   ui-thread: p50=${"%.1f".format(upct(0.5))} p90=${"%.1f".format(upct(0.9))} p99=${"%.1f".format(upct(0.99))} max=${"%.1f".format(u.lastOrNull() ?: 0.0)} over16=${"%.0f".format(u.count { it > 16.7 } * 100.0 / u.size.coerceAtLeast(1))}%")
    }

    /** The emulator's launcher sometimes shows "isn't responding"; it would swallow every touch. */
    private fun dismissSystemDialogs() {
        repeat(3) {
            val wait = device.findObject(By.text("Wait")) ?: device.findObject(By.text("Close app")) ?: return
            wait.click(); SystemClock.sleep(400)
        }
    }

    private fun note(line: String) { report.appendLine(line); android.util.Log.w("AfterglowPerf", line) }

    private val w get() = device.displayWidth
    private val h get() = device.displayHeight

    private fun flingUp(times: Int, steps: Int = 8) = repeat(times) { dismissSystemDialogs(); device.swipe(w / 2, (h * 0.78).toInt(), w / 2, (h * 0.25).toInt(), steps); SystemClock.sleep(120) }
    private fun flingDown(times: Int, steps: Int = 8) = repeat(times) { dismissSystemDialogs(); device.swipe(w / 2, (h * 0.3).toInt(), w / 2, (h * 0.8).toInt(), steps); SystemClock.sleep(120) }

    /** Drags the fast scroller (right edge) from [fromY] to [toY] (fractions of screen); screenshot before lifting. */
    private fun scrub(fromY: Float, toY: Float, name: String) {
        dismissSystemDialogs()
        // The scroller shows while the list moves; nudge the list, wait until it's grabbable.
        device.swipe(w / 2, (h * 0.65).toInt(), w / 2, (h * 0.45).toInt(), 10)
        val active = runCatching { compose.waitUntil(4000) { compose.onAllNodes(hasTestTag("fastScrollerActive"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() } }.isSuccess
        note("   scroller_grabbable=$active")
        val root = compose.onAllNodes(isRoot()).onFirst()
        root.performTouchInput { down(Offset(width - 10f, height * fromY)) }
        for (i in 1..30) root.performTouchInput { moveTo(Offset(width - 10f, height * (fromY + (toY - fromY) * i / 30f))) }
        compose.waitForIdle(); SystemClock.sleep(400)
        shot(name)
        root.performTouchInput { up() }
        compose.waitForIdle(); SystemClock.sleep(400)
    }

    private fun waitText(text: String, timeout: Long = 10_000) =
        compose.waitUntil(timeout) { compose.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty() }

    private fun clickText(text: String) { compose.onAllNodes(hasText(text)).onFirst().performClick(); compose.waitForIdle() }

    private fun waitFor(tag: String, timeout: Long = 15_000) = compose.waitUntil(timeout) { compose.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty() }

    private fun tab(name: String) { dismissSystemDialogs(); compose.onNode(hasTestTag("tab_$name")).performClick(); compose.waitForIdle(); SystemClock.sleep(400) }

    private var moved = false

    @Test
    fun fullFlow() {
        outDir.exists()
        val ctx = inst.targetContext
        val app = ctx.applicationContext as AfterglowApp
        app.store.deleteEverything()

        // A local stand-in for Instagram's embed: same card shape, no network.
        WebPool.testHtml = { url ->
            val reel = url.contains("/reel/")
            """<html><head><meta name="viewport" content="width=device-width,initial-scale=1"></head>
<body style="margin:0;background:#fff;font-family:sans-serif"><div style="border:1px solid #dbdbdb;border-radius:4px">
<div style="display:flex;align-items:center;padding:12px"><div style="width:32px;height:32px;border-radius:16px;background:#ccc"></div><b style="margin-left:10px">account</b></div>
<div style="width:100%;aspect-ratio:${if (reel) "4/5" else "1/1"};background:linear-gradient(135deg,#f0a,#60f)"></div>
<div style="padding:12px;color:#222">View more on Instagram</div><div style="padding:0 12px 14px;color:#999">♡ 💬 ↗</div></div></body></html>"""
        }

        // ---- Import
        val t0 = SystemClock.elapsedRealtime()
        val zip = SyntheticExport.build(File(ctx.cacheDir, "synthetic.zip"))
        note("zip_build_ms=${SystemClock.elapsedRealtime() - t0} size_kb=${zip.length() / 1024}")
        val t1 = SystemClock.elapsedRealtime()
        var lastPhase = ""; var phaseAt = SystemClock.elapsedRealtime()
        Importer(ctx, app.store).run(Uri.fromFile(zip)) { status, _ ->
            val phase = status.substringBefore(" of ").replace(Regex("\\d+$"), "").trim()
            if (phase != lastPhase) {
                val now = SystemClock.elapsedRealtime()
                if (lastPhase.isNotEmpty()) note("   import phase '$lastPhase' ${now - phaseAt}ms")
                lastPhase = phase; phaseAt = now
            }
        }
        note("import_ms=${SystemClock.elapsedRealtime() - t1}")
        zip.delete()

        // ---- Launch to first frame of Home
        val t2 = SystemClock.elapsedRealtime()
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        scenarioRef = scenario
        scenario.onActivity { it.window.addOnFrameMetricsAvailableListener(frameListener, android.os.Handler(frameThread.looper)) }
        dismissSystemDialogs()
        waitFor("home", 30_000)
        note("launch_to_home_ms=${SystemClock.elapsedRealtime() - t2}")
        SystemClock.sleep(800)
        shot("01_home")
        gfxReset(); flingUp(6); gfx("home_scroll"); shot("02_home_scrolled")
        flingDown(8)

        // ---- Rewind: every card renders; the people card opens a chat; chat details show its story.
        compose.onNode(hasTestTag("rewindCard")).performClick()
        waitFor("rewind")
        compose.waitUntil(20_000) { compose.onAllNodes(hasText("Counting…")).fetchSemanticsNodes().isEmpty() }
        SystemClock.sleep(600); shot("r1_rewind_intro")
        for (i in 2..6) { device.swipe((w * 0.85).toInt(), h / 2, (w * 0.15).toInt(), h / 2, 12); SystemClock.sleep(700); shot("r${i}_rewind") }
        device.swipe((w * 0.15).toInt(), h / 2, (w * 0.85).toInt(), h / 2, 12); SystemClock.sleep(300)
        repeat(4) { device.swipe((w * 0.15).toInt(), h / 2, (w * 0.85).toInt(), h / 2, 12); SystemClock.sleep(300) }
        device.swipe((w * 0.85).toInt(), h / 2, (w * 0.15).toInt(), h / 2, 12); SystemClock.sleep(700)
        compose.onAllNodes(hasText("1")).onFirst().performClick(); compose.waitForIdle()
        waitFor("thread"); SystemClock.sleep(500)
        compose.onNode(hasContentDescription("Chat details")).performClick(); compose.waitForIdle()
        SystemClock.sleep(1200); shot("r7_chat_details")
        device.swipe(w / 2, (h * 0.8).toInt(), w / 2, (h * 0.2).toInt(), 20); SystemClock.sleep(800); shot("r8_chat_story")
        compose.onAllNodes(hasText("Jump to a date")).onFirst().performClick(); compose.waitForIdle()
        SystemClock.sleep(800); shot("r9_date_picker")
        device.pressBack(); SystemClock.sleep(400)
        device.pressBack(); SystemClock.sleep(400)
        device.pressBack(); SystemClock.sleep(400)
        repeat(2) { if (compose.onAllNodes(hasTestTag("home")).fetchSemanticsNodes().isEmpty()) { device.pressBack(); SystemClock.sleep(400) } }
        waitFor("home")
        note("rewind_ok=true")

        // ---- Move saves to a new account: open → leave → come back → confirm, several times; nothing may repeat.
        com.afterglow.app.ui.TransferHooks.opener = { true }
        compose.onNode(hasTestTag("transferCard")).performClick()
        waitFor("transfer"); waitFor("currentItem"); SystemClock.sleep(600); shot("02a_transfer")
        fun currentKey(): String = compose.onNode(hasTestTag("currentItem"), useUnmergedTree = true).fetchSemanticsNode()
            .config.getOrElseNullable(androidx.compose.ui.semantics.SemanticsProperties.ContentDescription) { null }?.firstOrNull() ?: "?"
        val seen = ArrayList<String>()
        repeat(3) { round ->
            val k = currentKey(); seen += k
            compose.onNode(hasTestTag("openSave")).performScrollTo().performClick(); compose.waitForIdle()
            device.pressHome(); SystemClock.sleep(1200)
            device.executeShellCommand("am start -n com.afterglow.app/.MainActivity"); SystemClock.sleep(1500)
            runCatching { waitFor("askBar") }.onFailure { shot("02x_no_ask_round$round"); throw it }
            if (round == 0) shot("02b_transfer_ask")
            if (round == 1) clickText("Skip") else compose.onNode(hasTestTag("askSaved")).performClick()
            compose.waitForIdle(); SystemClock.sleep(700)
        }
        val after = currentKey(); seen += after
        moved = seen.toSet().size == seen.size && compose.onAllNodes(hasText("2 of", substring = true)).fetchSemanticsNodes().isNotEmpty()
        note("transfer_keys=${seen.joinToString { it.substringAfterLast("/", "").ifEmpty { it.takeLast(12) } }} distinct_and_counted=$moved")
        // Leave the screen and come back: progress must still be there and the order must continue, not restart.
        device.pressBack(); waitFor("home"); compose.onNode(hasTestTag("transferCard")).performClick(); waitFor("currentItem"); SystemClock.sleep(600)
        val resumed = currentKey()
        note("transfer_resume_continues=${resumed == after}")
        moved = moved && resumed == after
        shot("02c_transfer_progress")
        clickText("Done · 3"); SystemClock.sleep(700); shot("02d_transfer_done_list")
        com.afterglow.app.ui.TransferHooks.opener = null
        device.pressBack(); waitFor("home")

        // ---- Profile / saved grid: flings, then one drag on the fast scroller
        tab("Profile"); shot("03_profile")
        gfxReset(); flingUp(12, steps = 6); gfx("saved_grid_fling"); shot("04_saved_grid")
        scrub(0.2f, 0.78f, "05_fast_scroll_drag")
        shot("06_after_fast_scroll")
        val reachedDeep = compose.onAllNodes(hasTestTag("post_300")).fetchSemanticsNodes().isNotEmpty() ||
            compose.onAllNodes(hasTestTag("post_330")).fetchSemanticsNodes().isNotEmpty() ||
            compose.onAllNodes(hasTestTag("post_360")).fetchSemanticsNodes().isNotEmpty()
        note("fast_scroll_reached_deep_posts=$reachedDeep")
        tab("Profile") // reselect -> back to top
        SystemClock.sleep(900); shot("07_reselect_top")

        // ---- Open a saved post in the viewer, swipe through
        val tv = SystemClock.elapsedRealtime()
        compose.onNode(hasTestTag("post_4")).performClick()
        waitFor("viewer")
        val readyFirst = runCatching { waitFor("embedReady", 20_000); SystemClock.elapsedRealtime() - tv }.getOrElse { -1L }
        note("first_embed_ready_ms=$readyFirst (includes first WebView start)")
        shot("08_viewer")
        gfxReset()
        repeat(5) {
            flingUp(1, steps = 10)
            val ts = SystemClock.elapsedRealtime()
            val ok = runCatching { compose.waitUntil(8000) { compose.onAllNodes(hasTestTag("embedReady")).fetchSemanticsNodes().size >= 1 } }.isSuccess
            note("   swipe ${it + 1}: embed visible after ${SystemClock.elapsedRealtime() - ts}ms ok=$ok")
        }
        SystemClock.sleep(800); gfx("viewer_swipes"); shot("09_viewer_after_swipes")
        device.pressBack(); SystemClock.sleep(700); shot("10_back_to_grid")

        // ---- Messages
        tab("Messages"); shot("11_inbox")
        gfxReset(); flingUp(4); gfx("inbox_scroll"); flingDown(5)
        val t3 = SystemClock.elapsedRealtime()
        compose.onAllNodes(hasText("Mira Kale")).onFirst().performClick()
        waitFor("thread"); note("open_big_thread_ms=${SystemClock.elapsedRealtime() - t3}")
        SystemClock.sleep(600); shot("12_thread")
        gfxReset(); flingDown(15, steps = 6); gfx("thread_fling_4000_msgs"); shot("13_thread_scrolled")
        scrub(0.5f, 0.12f, "14_thread_fast_scroll_drag")
        shot("15_thread_after_scrub")
        compose.onNode(hasContentDescription("Chat details")).performClick()
        waitText("Jump to first message"); SystemClock.sleep(900); shot("16_chat_info")
        device.pressBack(); SystemClock.sleep(1200); compose.waitForIdle()
        note("still_in_thread_after_sheet=${compose.onAllNodes(hasTestTag("thread")).fetchSemanticsNodes().isNotEmpty()}")
        // Photo bubble -> viewer
        if (compose.onAllNodes(hasTestTag("jumpLatest")).fetchSemanticsNodes().isNotEmpty()) compose.onNode(hasTestTag("jumpLatest")).performClick()
        SystemClock.sleep(1200)
        val photos = compose.onAllNodes(hasContentDescription("Photo")).fetchSemanticsNodes()
        note("photo_bubbles_visible=${photos.size}")
        if (photos.isNotEmpty()) {
            compose.onAllNodes(hasContentDescription("Photo")).onFirst().performClick()
            waitFor("photos"); SystemClock.sleep(800); shot("17_photo_viewer")
            device.pressBack(); SystemClock.sleep(500)
        }
        device.pressBack(); SystemClock.sleep(600)

        // ---- Stories
        tab("Home")
        waitText("Your story"); clickText("Your story")
        waitFor("stories"); SystemClock.sleep(1200); shot("18_story")
        SystemClock.sleep(6000); shot("19_story_next")
        device.pressBack(); SystemClock.sleep(600)

        // ---- Reels, Search, Music, Settings, Activity
        tab("Reels"); SystemClock.sleep(1500); shot("20_reels")
        gfxReset(); flingUp(3, steps = 10); SystemClock.sleep(600); gfx("reels_swipes")
        tab("Search"); shot("21_search_explore")
        compose.onAllNodes(hasSetTextAction()).onFirst().performTextInput("aloo")
        waitText("Posts ·", 8000); SystemClock.sleep(600); shot("22_search_results")
        device.pressBack(); SystemClock.sleep(300)
        tab("Profile"); tab("Profile"); SystemClock.sleep(1200)
        waitText("Saved music"); clickText("Saved music"); waitText("Search songs"); SystemClock.sleep(700); shot("23_music")
        device.pressBack(); waitFor("savedGrid"); waitText("Your activity")
        clickText("Your activity"); waitText("Interactions"); SystemClock.sleep(700); shot("24_activity")
        device.pressBack(); waitFor("savedGrid")
        SystemClock.sleep(1000); compose.waitForIdle()
        repeat(2) { if (compose.onAllNodes(hasText("Your name in chats")).fetchSemanticsNodes().isEmpty()) { compose.onAllNodes(hasContentDescription("Settings")).onFirst().performClick(); SystemClock.sleep(1500) } }
        waitText("Your name in chats"); SystemClock.sleep(700); shot("25_settings")
        device.pressBack(); waitFor("savedGrid")
        // Collections and stories sections of the profile
        compose.onNode(hasTestTag("section_Collections")).performClick(); SystemClock.sleep(900); shot("26_collections")
        compose.onNode(hasTestTag("section_Stories")).performClick(); SystemClock.sleep(1500); shot("27_story_archive")

        val mem = shell("dumpsys meminfo $pkg").lineSequence().firstOrNull { it.contains("TOTAL PSS") || it.trim().startsWith("TOTAL") }
        note("meminfo: ${mem?.trim()}")
        writeOut("report.txt", report.toString().toByteArray())
        scenario.close()
        assertTrue("fast scroller should reach posts beyond #300", reachedDeep)
        assertTrue("transfer progress should count", moved)
    }

}
