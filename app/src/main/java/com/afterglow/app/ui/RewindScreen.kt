package com.afterglow.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.afterglow.app.data.Library
import com.afterglow.core.Rewind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle as JTextStyle
import java.util.Locale

/** Rewind: a swipeable recap of the export, computed on the phone. */
@Composable
fun RewindScreen(vm: AppViewModel, lib: Library) {
    val years = remember(lib) { Rewind.years(lib.export) }
    var year by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<Int?>(null) }
    val summary by produceState<Rewind.Summary?>(null, lib, year) {
        value = null
        value = withContext(Dispatchers.Default) { Rewind.summary(lib.export, lib.me, year) }
    }
    Column(Modifier.fillMaxSize().testTag("rewind")) {
        TopBar("Rewind", onBack = { vm.pop() }, subtitle = if (year == null) "All time" else year.toString())
        LazyRow(contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item { Chip("All time", year == null) { year = null } }
            items(years) { y -> Chip(y.toString(), year == y) { year = y } }
        }
        Spacer(Modifier.height(12.dp))
        val s = summary
        when {
            s == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Counting…", style = Ag.small, color = Ag.muted) }
            s.isEmpty -> Empty("Nothing from ${year ?: "this export"}", "Try another year.")
            else -> RewindPager(vm, lib, s)
        }
    }
}

@Composable
private fun RewindPager(vm: AppViewModel, lib: Library, s: Rewind.Summary) {
    val pages = buildList<@Composable () -> Unit> {
        add { IntroCard(lib, s) }
        if (s.topPeople.isNotEmpty()) add { PeopleCard(vm, lib, s) }
        if (s.busiestHour != null) add { RhythmCard(lib, s) }
        if (s.topWords.isNotEmpty() || s.topEmojis.isNotEmpty()) add { WordsCard(lib, s) }
        if (s.saved > 0) add { SavedCard(s) }
        add { ExtrasCard(s) }
    }
    val pager = rememberPagerState { pages.size }
    Column(Modifier.fillMaxSize()) {
        HorizontalPager(pager, Modifier.weight(1f), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp), pageSpacing = 12.dp, key = { it }) { i ->
            Column(
                Modifier.fillMaxSize().cyanGlow(RoundedCornerShape(28.dp), 10.dp).glass(RoundedCornerShape(28.dp), strong = true)
                    .verticalScroll(rememberScrollState()).padding(24.dp),
            ) { pages[i]() }
        }
        Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(vertical = 14.dp), horizontalArrangement = Arrangement.Center) {
            repeat(pages.size) { i ->
                Box(
                    Modifier.padding(horizontal = 3.dp).height(6.dp).width(if (i == pager.currentPage) 18.dp else 6.dp).clip(CircleShape)
                        .background(if (i == pager.currentPage) Ag.ember else Ag.s2),
                )
            }
        }
    }
}

/** Home card that opens Rewind. */
@Composable
fun RewindCard(vm: AppViewModel, lib: Library) {
    val total = remember(lib) { lib.threads.sumOf { it.messages.size } }
    val shape = RoundedCornerShape(18.dp)
    Row(
        Modifier.fillMaxWidth().glass(shape).pressable { vm.push(Route.Rewind) }.padding(14.dp).testTag("rewindCard"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(42.dp).cyanGlow(RoundedCornerShape(12.dp)).clip(RoundedCornerShape(12.dp)).background(Ag.glow), contentAlignment = Alignment.Center) {
            androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Rounded.AutoAwesome, null, tint = androidx.compose.ui.graphics.Color.White)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("Rewind", style = Ag.bodyStrong, color = Ag.text)
            Text("Your people, words and habits from ${Fmt.count(total)} messages", style = Ag.small, color = Ag.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable private fun Kicker(t: String) = Text(t.uppercase(), style = Ag.micro.copy(letterSpacing = 1.6.sp), color = Ag.ember)
@Composable private fun Big(t: String) = Text(t, style = Ag.display.copy(fontSize = 46.sp, lineHeight = 50.sp), color = Ag.text)
@Composable private fun Line(t: String, color: androidx.compose.ui.graphics.Color = Ag.muted) = Text(t, style = Ag.body, color = color)
@Composable private fun Gap(h: Int) = Spacer(Modifier.height(h.dp))

private fun hourLabel(h: Int) = when (h) { 0 -> "midnight"; 12 -> "noon"; in 1..11 -> "$h am"; else -> "${h - 12} pm" }
private val dayFmt = DateTimeFormatter.ofPattern("d MMMM yyyy")

@Composable
private fun NoMe(lib: Library) {
    if (lib.me == null) {
        Gap(14)
        Text("Pick your name in Settings › Your name in chats to split messages you sent from ones you got.", style = Ag.small, color = Ag.faint)
    }
}

@Composable
private fun IntroCard(lib: Library, s: Rewind.Summary) {
    Kicker(if (s.year == null) "Your Instagram, all of it" else "Your ${s.year} on Instagram")
    Gap(18)
    Big(Fmt.count(s.totalMessages))
    Line("messages across ${Fmt.count(s.activeChats)} chats")
    Gap(20)
    if (lib.me != null && s.totalMessages > 0) {
        val share = s.messagesSent * 100 / s.totalMessages
        SplitBar(share / 100f)
        Gap(8)
        Line("You sent ${Fmt.count(s.messagesSent)} (${share}%) and got ${Fmt.count(s.messagesReceived)}.")
    }
    s.firstActivity?.let { Gap(20); Line("Earliest thing in ${if (s.year == null) "your export" else "this year"}: ${it.format(dayFmt)}.") }
    s.busiestDay?.let { (d, n) -> Gap(8); Line("Busiest day: ${d.format(dayFmt)}, with ${Fmt.count(n)} messages.") }
    NoMe(lib)
}

@Composable
private fun SplitBar(fraction: Float) {
    Canvas(Modifier.fillMaxWidth().height(10.dp)) {
        val r = CornerRadius(size.height / 2)
        drawRoundRect(Ag.s2, cornerRadius = r)
        drawRoundRect(Ag.glow, size = Size(size.width * fraction.coerceIn(0.02f, 1f), size.height), cornerRadius = r)
    }
}

@Composable
private fun PeopleCard(vm: AppViewModel, lib: Library, s: Rewind.Summary) {
    Kicker("Your people")
    Gap(6)
    Text("Who you talked to most", style = Ag.title, color = Ag.text)
    Gap(18)
    val max = s.topPeople.maxOf { it.messages }.coerceAtLeast(1)
    s.topPeople.forEachIndexed { i, p ->
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).pressable { vm.push(Route.Thread(p.threadId)) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("${i + 1}", style = Ag.heading, color = if (i == 0) Ag.ember else Ag.faint, modifier = Modifier.width(22.dp))
            Avatar(p.name, 40.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(p.name, style = Ag.bodyStrong, color = Ag.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(5.dp))
                SplitBar(p.messages.toFloat() / max)
                Spacer(Modifier.height(4.dp))
                Text("${Fmt.count(p.messages)} messages" + if (lib.me != null) " · you sent ${p.fromMe * 100 / p.messages.coerceAtLeast(1)}%" else "", style = Ag.micro, color = Ag.muted)
            }
        }
    }
}

@Composable
private fun RhythmCard(lib: Library, s: Rewind.Summary) {
    Kicker("Your rhythm")
    Gap(6)
    Text("Most active around ${hourLabel(s.busiestHour!!)}", style = Ag.title, color = Ag.text)
    s.busiestWeekday?.let { Line("and on ${it.getDisplayName(JTextStyle.FULL, Locale.getDefault())}s.") }
    Gap(22)
    HourChart(s.hours)
    Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
        listOf("12a", "6a", "12p", "6p").forEach { Text(it, style = Ag.micro, color = Ag.faint, modifier = Modifier.weight(1f)) }
    }
    Gap(18)
    val night = (0..4).sumOf { s.hours[it] }
    val total = s.hours.sum().coerceAtLeast(1)
    Line(
        if (night * 100 / total >= 15) "${night * 100 / total}% of it after midnight. A night owl."
        else if ((5..8).sumOf { s.hours[it] } * 100 / total >= 15) "An early riser: lots before 9 am."
        else "Mostly daytime and evenings.",
    )
    NoMe(lib)
}

@Composable
private fun HourChart(hours: IntArray) {
    val max = (hours.maxOrNull() ?: 0).coerceAtLeast(1)
    Canvas(Modifier.fillMaxWidth().height(140.dp)) {
        val w = size.width / 24f
        for (h in 0 until 24) {
            val bh = (size.height * hours[h] / max).coerceAtLeast(3f)
            drawRoundRect(
                if (hours[h] == max) Ag.glow else androidx.compose.ui.graphics.SolidColor(Ag.rose.copy(alpha = 0.55f)),
                topLeft = Offset(h * w + w * 0.15f, size.height - bh), size = Size(w * 0.7f, bh), cornerRadius = CornerRadius(w * 0.3f),
            )
        }
    }
}

@Composable
private fun WordsCard(lib: Library, s: Rewind.Summary) {
    Kicker("Your words")
    Gap(6)
    Text(if (lib.me != null) "What you typed most" else "Most used words", style = Ag.title, color = Ag.text)
    Gap(16)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val max = s.topWords.maxOfOrNull { it.second } ?: 1
        s.topWords.forEach { (w, n) ->
            Box(Modifier.glass(RoundedCornerShape(50)).padding(horizontal = 14.dp, vertical = 8.dp)) {
                Text(w, style = Ag.heading.copy(fontSize = (14 + 10 * n / max).sp), color = Ag.text)
            }
        }
    }
    if (s.topEmojis.isNotEmpty()) {
        Gap(24)
        Text("Favourite emoji", style = Ag.heading, color = Ag.muted)
        Gap(8)
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.Bottom) {
            s.topEmojis.forEachIndexed { i, (e, n) ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(e, fontSize = if (i == 0) 44.sp else 28.sp)
                    Text(Fmt.count(n), style = Ag.micro, color = Ag.faint)
                }
            }
        }
    }
    NoMe(lib)
}

@Composable
private fun SavedCard(s: Rewind.Summary) {
    Kicker("What you kept")
    Gap(18)
    Big(Fmt.count(s.saved))
    Line("saved posts" + if (s.savedReels > 0) ", ${s.savedReels * 100 / s.saved}% of them reels" else "")
    if (s.topCreators.isNotEmpty()) {
        Gap(22)
        Text("Creators you saved most", style = Ag.heading, color = Ag.muted)
        Gap(6)
        s.topCreators.forEach { (u, n) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                Avatar(u, 30.dp); Spacer(Modifier.width(10.dp))
                Text("@$u", style = Ag.body, color = Ag.text, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(Fmt.count(n), style = Ag.small, color = Ag.muted)
            }
        }
    }
    if (s.topHashtags.isNotEmpty()) {
        Gap(18)
        Text(s.topHashtags.joinToString("   ") { "#${it.first}" }, style = Ag.body, color = Ag.link)
    }
}

@Composable
private fun ExtrasCard(s: Rewind.Summary) {
    Kicker("And also")
    Gap(14)
    val rows = listOf(
        "Photos you sent in chats" to s.photosShared,
        "Voice messages" to s.voiceNotes,
        "Posts you liked" to s.liked,
        "Stories you posted" to s.stories,
        "Comments you wrote" to s.comments,
        "Searches" to s.searches,
    ).filter { it.second > 0 }
    rows.forEach { (label, n) ->
        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = Ag.body, color = Ag.muted, modifier = Modifier.weight(1f))
            Text(Fmt.count(n), style = Ag.title, color = Ag.text)
        }
    }
    if (s.topArtists.isNotEmpty()) {
        Gap(12)
        Text("Most added to your stories: ${s.topArtists.first().first}", style = Ag.body, color = Ag.text)
    }
    if (rows.isEmpty() && s.topArtists.isEmpty()) Line("That's everything for this period.")
    Gap(20)
    Text("Worked out on this phone from your export. Nothing was sent anywhere.", style = Ag.micro, color = Ag.faint, textAlign = TextAlign.Start)
}

// ---------------------------------------------------------------- per-chat story

/** "Your story together": the shape of one chat over time, shown in the chat's details sheet. */
@Composable
fun ChatStoryPanel(lib: Library, t: com.afterglow.core.ChatThread, onPickDate: () -> Unit) {
    val story by produceState<Rewind.ChatStory?>(null, t) { value = withContext(Dispatchers.Default) { Rewind.chat(t) } }
    val c = story ?: return
    Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().glass(RoundedCornerShape(20.dp)).padding(18.dp)) {
        Text("YOUR STORY TOGETHER", style = Ag.micro.copy(letterSpacing = 1.4.sp), color = Ag.ember)
        Spacer(Modifier.height(10.dp))
        val f = c.first; val l = c.last
        if (f != null && l != null) {
            Text("${f.format(dayFmt)} → ${l.format(dayFmt)}", style = Ag.heading, color = Ag.text)
            Text("${Fmt.count(c.activeDays)} days with messages", style = Ag.small, color = Ag.muted)
        }
        if (c.months.size >= 2) {
            Spacer(Modifier.height(14.dp))
            MonthChart(c.months.map { it.second })
            Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                Text(c.months.first().first.format(DateTimeFormatter.ofPattern("MMM yy")), style = Ag.micro, color = Ag.faint, modifier = Modifier.weight(1f))
                Text(c.months.last().first.format(DateTimeFormatter.ofPattern("MMM yy")), style = Ag.micro, color = Ag.faint)
            }
        }
        Spacer(Modifier.height(10.dp))
        @Composable fun stat(label: String, value: String) = Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
            Text(label, style = Ag.small, color = Ag.muted, modifier = Modifier.weight(1f))
            Text(value, style = Ag.small.semibold, color = Ag.text, textAlign = TextAlign.End)
        }
        c.busiestMonth?.let { (m, n) -> stat("Busiest month", "${m.format(DateTimeFormatter.ofPattern("MMMM yyyy"))} · ${Fmt.count(n)}") }
        if (c.longestStreak > 1) stat("Longest daily streak", "${c.longestStreak} days" + (c.longestStreakEnd?.let { ", to ${it.format(DateTimeFormatter.ofPattern("d MMM yyyy"))}" } ?: ""))
        if (c.longestGapDays > 6) stat("Longest quiet spell", "${c.longestGapDays} days")
        c.busiestHour?.let { stat("Usually around", hourLabel(it)) }
        if (c.photos > 0) stat("Photos", Fmt.count(c.photos))
        if (c.voiceNotes > 0) stat("Voice messages", Fmt.count(c.voiceNotes))
        if (c.bySender.size == 2 || (c.bySender.size in 2..4)) {
            Spacer(Modifier.height(8.dp))
            c.bySender.forEach { (who, n) ->
                val name = if (who == lib.me) "You" else who
                stat(name, "${Fmt.count(n)} messages" + (c.replyMinutes[who]?.let { " · replies in ~${mins(it)}" } ?: ""))
            }
        }
        if (c.topEmojis.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text(c.topEmojis.joinToString("  ") { it.first }, fontSize = 26.sp)
        }
        Spacer(Modifier.height(14.dp))
        PillButton("Jump to a date", Modifier.fillMaxWidth(), primary = true, onClick = onPickDate)
    }
}

private fun mins(m: Int) = when { m < 1 -> "a minute"; m < 60 -> "$m min"; m < 60 * 24 -> "${m / 60} h"; else -> "${m / 1440} d" }

@Composable
private fun MonthChart(values: List<Int>) {
    val max = (values.maxOrNull() ?: 0).coerceAtLeast(1)
    Canvas(Modifier.fillMaxWidth().height(64.dp)) {
        val w = size.width / values.size
        values.forEachIndexed { i, v ->
            val h = (size.height * v / max).coerceAtLeast(if (v > 0) 3f else 1f)
            drawRoundRect(
                if (v == max) Ag.glow else androidx.compose.ui.graphics.SolidColor(Ag.rose.copy(alpha = if (v > 0) 0.6f else 0.15f)),
                topLeft = Offset(i * w + w * 0.12f, size.height - h), size = Size((w * 0.76f).coerceAtLeast(1f), h),
                cornerRadius = CornerRadius((w * 0.3f).coerceAtMost(6f)),
            )
        }
    }
}

/** Date picker limited to the chat's first and last day. Returns the chosen date. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun ChatDatePicker(t: com.afterglow.core.ChatThread, onPick: (LocalDate) -> Unit, onDismiss: () -> Unit) {
    val zone = java.time.ZoneId.systemDefault()
    val firstMs = t.messages.firstOrNull { it.timeMs != null }?.timeMs
    val lastMs = t.messages.lastOrNull { it.timeMs != null }?.timeMs
    if (firstMs == null || lastMs == null) { onDismiss(); return }
    val utc = java.time.ZoneOffset.UTC
    fun utcMs(ms: Long) = java.time.Instant.ofEpochMilli(ms).atZone(zone).toLocalDate().atStartOfDay(utc).toInstant().toEpochMilli()
    val lo = utcMs(firstMs); val hi = utcMs(lastMs)
    val state = androidx.compose.material3.rememberDatePickerState(
        initialSelectedDateMillis = hi,
        yearRange = java.time.Instant.ofEpochMilli(firstMs).atZone(zone).year..java.time.Instant.ofEpochMilli(lastMs).atZone(zone).year,
        selectableDates = object : androidx.compose.material3.SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis in lo..hi
        },
    )
    androidx.compose.material3.DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = {
                state.selectedDateMillis?.let { onPick(java.time.Instant.ofEpochMilli(it).atZone(utc).toLocalDate()) } ?: onDismiss()
            }) { Text("Go", color = Ag.ember) }
        },
        dismissButton = { androidx.compose.material3.TextButton(onClick = onDismiss) { Text("Cancel", color = Ag.muted) } },
        colors = androidx.compose.material3.DatePickerDefaults.colors(containerColor = Ag.bgSolid),
    ) {
        androidx.compose.material3.DatePicker(
            state,
            colors = androidx.compose.material3.DatePickerDefaults.colors(
                containerColor = Ag.bgSolid, selectedDayContainerColor = Ag.ember, selectedDayContentColor = Ag.bg,
                todayDateBorderColor = Ag.ember, todayContentColor = Ag.ember,
            ),
        )
    }
}
