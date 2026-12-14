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
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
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
        inst.waitForIdleSync()
        SystemClock.sleep(350)
        val b: Bitmap = ui.takeScreenshot() ?: return
        val out = ByteArrayOutputStream()
        Bitmap.createScaledBitmap(b, b.width / 2, b.height / 2, true).compress(Bitmap.CompressFormat.PNG, 100, out)
        writeOut("$name.png", out.toByteArray())
    }

    private fun gfxReset() { shell("dumpsys gfxinfo $pkg reset") }

    /** Frame stats since the last reset: total, janky %, and 50/90/95/99th percentile frame times. */
    private fun gfx(label: String) {
        val s = shell("dumpsys gfxinfo $pkg")
        fun grab(key: String) = Regex("$key:\\s*([^\\n]+)").find(s)?.groupValues?.get(1)?.trim() ?: "?"
        val line = "$label: frames=${grab("Total frames rendered")} janky=${grab("Janky frames")} p50=${grab("50th percentile")} " +
            "p90=${grab("90th percentile")} p95=${grab("95th percentile")} p99=${grab("99th percentile")}"
        report.appendLine(line)
        android.util.Log.w("AfterglowPerf", line)
    }

    private fun note(line: String) { report.appendLine(line); android.util.Log.w("AfterglowPerf", line) }

    private val w get() = device.displayWidth
    private val h get() = device.displayHeight

    private fun flingUp(times: Int, steps: Int = 8) = repeat(times) { device.swipe(w / 2, (h * 0.78).toInt(), w / 2, (h * 0.25).toInt(), steps); SystemClock.sleep(120) }
    private fun flingDown(times: Int, steps: Int = 8) = repeat(times) { device.swipe(w / 2, (h * 0.3).toInt(), w / 2, (h * 0.8).toInt(), steps); SystemClock.sleep(120) }

    /** Drags along the right edge (the fast scroller) from [fromY] to [toY] fractions; screenshot before lifting. */
    private fun scrub(fromY: Float, toY: Float, name: String) {
        val x = (w - 12).toFloat()
        val t0 = SystemClock.uptimeMillis()
        fun ev(action: Int, y: Float, t: Long) {
            val e = MotionEvent.obtain(t0, t, action, x, y, 0).apply { source = InputDevice.SOURCE_TOUCHSCREEN }
            ui.injectInputEvent(e, true); e.recycle()
        }
        var t = t0
        ev(MotionEvent.ACTION_DOWN, h * fromY, t)
        for (i in 1..30) { t += 16; ev(MotionEvent.ACTION_MOVE, h * (fromY + (toY - fromY) * i / 30f), t); SystemClock.sleep(16) }
        SystemClock.sleep(250)
        shot(name)
        ev(MotionEvent.ACTION_UP, h * toY, t + 16)
        SystemClock.sleep(300)
    }

    private fun waitFor(tag: String, timeout: Long = 15_000) = compose.waitUntil(timeout) { compose.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty() }

    private fun tab(name: String) { compose.onNode(hasTestTag("tab_$name")).performClick(); compose.waitForIdle(); SystemClock.sleep(400) }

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
        Importer(ctx, app.store).run(Uri.fromFile(zip)) { _, _ -> }
        note("import_ms=${SystemClock.elapsedRealtime() - t1}")
        zip.delete()

        // ---- Launch to first frame of Home
        val t2 = SystemClock.elapsedRealtime()
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        waitFor("home", 30_000)
        note("launch_to_home_ms=${SystemClock.elapsedRealtime() - t2}")
        SystemClock.sleep(800)
        shot("01_home")
        gfxReset(); flingUp(6); gfx("home_scroll"); shot("02_home_scrolled")
        flingDown(8)

        // ---- Profile / saved grid: flings, then one drag on the fast scroller
        tab("Profile"); shot("03_profile")
        gfxReset(); flingUp(12, steps = 6); gfx("saved_grid_fling"); shot("04_saved_grid")
        flingUp(1)
        scrub(0.2f, 0.78f, "05_fast_scroll_drag")
        shot("06_after_fast_scroll")
        val reachedDeep = compose.onAllNodes(hasTestTag("post_300")).fetchSemanticsNodes().isNotEmpty() ||
            compose.onAllNodes(hasTestTag("post_330")).fetchSemanticsNodes().isNotEmpty() ||
            compose.onAllNodes(hasTestTag("post_360")).fetchSemanticsNodes().isNotEmpty()
        note("fast_scroll_reached_deep_posts=$reachedDeep")
        tab("Profile") // reselect -> back to top
        SystemClock.sleep(900); shot("07_reselect_top")

        // ---- Open a saved post in the viewer, swipe through
        compose.onNode(hasTestTag("post_4")).performClick()
        waitFor("viewer"); SystemClock.sleep(1500); shot("08_viewer")
        gfxReset(); flingUp(6, steps = 10); SystemClock.sleep(800); gfx("viewer_swipes"); shot("09_viewer_after_swipes")
        device.pressBack(); SystemClock.sleep(700); shot("10_back_to_grid")

        // ---- Messages
        tab("Messages"); shot("11_inbox")
        gfxReset(); flingUp(4); gfx("inbox_scroll"); flingDown(5)
        val t3 = SystemClock.elapsedRealtime()
        compose.onAllNodes(hasText("Mira Kale")).onFirst().performClick()
        waitFor("thread"); note("open_big_thread_ms=${SystemClock.elapsedRealtime() - t3}")
        SystemClock.sleep(600); shot("12_thread")
        gfxReset(); flingDown(15, steps = 6); gfx("thread_fling_4000_msgs"); shot("13_thread_scrolled")
        flingDown(1)
        scrub(0.5f, 0.12f, "14_thread_fast_scroll_drag")
        shot("15_thread_after_scrub")
        compose.onNode(hasContentDescription("Chat details")).performClick(); SystemClock.sleep(900); shot("16_chat_info")
        device.pressBack(); SystemClock.sleep(500)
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
        compose.onAllNodes(hasText("Your story")).onFirst().performClick()
        waitFor("stories"); SystemClock.sleep(1200); shot("18_story")
        SystemClock.sleep(6000); shot("19_story_next")
        device.pressBack(); SystemClock.sleep(600)

        // ---- Reels, Search, Music, Settings, Activity
        tab("Reels"); SystemClock.sleep(1500); shot("20_reels")
        gfxReset(); flingUp(3, steps = 10); SystemClock.sleep(600); gfx("reels_swipes")
        tab("Search"); shot("21_search_explore")
        compose.onNode(hasTestTag("search")).performClick()
        device.executeShellCommand("input text aloo"); SystemClock.sleep(1200); shot("22_search_results")
        device.pressBack(); SystemClock.sleep(300)
        tab("Profile")
        compose.onAllNodes(hasText("Saved music")).onFirst().performClick(); SystemClock.sleep(800); shot("23_music")
        device.pressBack(); SystemClock.sleep(500)
        compose.onAllNodes(hasText("Your activity")).onFirst().performClick(); SystemClock.sleep(800); shot("24_activity")
        device.pressBack(); SystemClock.sleep(500)
        compose.onNode(hasContentDescription("Settings")).performClick(); SystemClock.sleep(800); shot("25_settings")

        val mem = shell("dumpsys meminfo $pkg").lineSequence().firstOrNull { it.contains("TOTAL PSS") || it.trim().startsWith("TOTAL") }
        note("meminfo: ${mem?.trim()}")
        writeOut("report.txt", report.toString().toByteArray())
        scenario.close()
        assertTrue("fast scroller should reach posts beyond #300", reachedDeep)
    }

}
