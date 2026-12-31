package com.ailem.okuma

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.YearMonth

@Composable
fun StatsScreen(dao: ReadingDao, kids: List<Child>, back: () -> Unit) {
    val books by remember { dao.allBooks() }.collectAsState(emptyList())
    val records by remember { dao.allRecords() }.collectAsState(emptyList())
    val today = LocalDate.now().toEpochDay()
    var period by remember { mutableStateOf(0) }
    var from by remember { mutableStateOf(today - 29) }
    var to by remember { mutableStateOf(today) }
    var selected by remember { mutableStateOf(0L) }
    val start = when (period) {
        0 -> today - 6
        1 -> today - 29
        2 -> today - 364
        3 -> records.minOfOrNull { it.date } ?: today
        else -> minOf(from, to)
    }
    val end = if (period == 4) maxOf(from, to) else today
    val shown = kids.filter { selected == 0L || it.id == selected }
    val owner = books.associate { it.id to it.childId }
    val byChild = records.groupBy { owner[it.bookId] }
    val totals = shown.map { c -> c to byChild[c.id].orEmpty().filter { it.date in start..end }.sumOf { it.pages } }

    Scaffold(topBar = { TopAppBar(title = { Text("Analiz") }, navigationIcon = { TextButton(onClick = back) { Text("‹ Geri") } }) }) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize(), contentPadding = PaddingValues(16.dp)) {
            item {
                Chips(listOf("Haftalık", "Aylık", "Yıllık", "Tümü", "Özel").mapIndexed { i, t -> i to t }, period) { period = it }
                if (period == 4) {
                    DateButton("İlk gün", from) { from = it }
                    DateButton("Son gün", to) { to = it }
                }
                Chips(listOf(0L to "Tüm çocuklar") + kids.map { it.id to it.name }, selected) { selected = it }
                Text("${show(start)} – ${show(end)}")
                if (selected == 0L && kids.size > 1) {
                    Text("Karşılaştırma (sayfa)", style = MaterialTheme.typography.titleLarge)
                    val max = totals.maxOfOrNull { it.second } ?: 0
                    totals.forEach { (c, n) -> Share(c.name, "$n", if (max == 0) 0f else n.toFloat() / max, Color(c.color)) }
                }
            }
            items(shown) { c ->
                val childBooks = books.filter { it.childId == c.id }
                ChildStats(c, childBooks, byChild[c.id].orEmpty(), start, end, today)
            }
        }
    }
}

@Composable
fun ChildStats(c: Child, books: List<Book>, all: List<Record>, start: Long, end: Long, today: Long) {
    val list = all.filter { it.date in start..end }
    // Ortalama ve hedef, ilk kayıttan önceki günleri saymaz
    val first = maxOf(start, all.minOfOrNull { it.date } ?: start)
    val days = (end - first + 1).coerceAtLeast(1)
    val perDay = list.groupBy { it.date }
    val total = list.sumOf { it.pages }

    val dates = all.map { it.date }.toSet()
    var day = if (today in dates) today else today - 1
    var streak = 0
    while (day in dates) { streak++; day-- }
    var best = 0
    var run = 0
    var previous = Long.MIN_VALUE
    perDay.keys.sorted().forEach {
        run = if (it == previous + 1) run + 1 else 1
        best = maxOf(best, run)
        previous = it
    }
    val hit = perDay.values.count { d -> d.sumOf { if (c.goalInMinutes) it.minutes else it.pages } >= c.goal }

    val bars = if (end - start <= 31) (start..end).map { d ->
        LocalDate.ofEpochDay(d).dayOfMonth.toString() to perDay[d].orEmpty().sumOf { it.pages }
    } else {
        val months = list.groupBy { YearMonth.from(LocalDate.ofEpochDay(it.date)) }
        val last = YearMonth.from(LocalDate.ofEpochDay(end))
        generateSequence(YearMonth.from(LocalDate.ofEpochDay(minOf(first, end)))) { it.plusMonths(1) }
            .takeWhile { it <= last }
            .map { "${it.monthValue}/${it.year % 100}" to months[it].orEmpty().sumOf { r -> r.pages } }.toList()
    }
    val genreOf = books.associate { it.id to it.genre }
    val genres = list.groupBy { genreOf[it.bookId] ?: "Diğer" }.mapValues { g -> g.value.sumOf { it.pages } }
        .toList().sortedByDescending { it.second }

    Card(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Column(Modifier.padding(16.dp)) {
            Text(c.name, color = Color(c.color), style = MaterialTheme.typography.headlineSmall)
            Text("Toplam sayfa: $total")
            Text("Bitirilen kitap: ${books.count { it.endDate?.let { d -> d in start..end } == true }}")
            Text("Günlük ortalama: ${"%.1f".format(total.toDouble() / days)} sayfa")
            Text("Güncel seri: $streak gün · Dönemin en uzun serisi: $best gün")
            Text("Hedef tutturma: " + if (c.goal > 0) "%${hit * 100 / days}" else "hedef yok")
            Spacer(Modifier.height(12.dp))
            val max = (bars.maxOfOrNull { it.second } ?: 0).coerceAtLeast(1)
            Row(Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.Bottom) {
                bars.forEach { (label, n) ->
                    Column(Modifier.width(36.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(if (n > 0) "$n" else "", style = MaterialTheme.typography.labelSmall)
                        Box(Modifier.width(22.dp).height((100f * n / max).dp + 2.dp).background(Color(c.color)))
                        Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                    }
                }
            }
            if (genres.isNotEmpty()) Text("Türlere göre", style = MaterialTheme.typography.titleMedium)
            genres.forEach { (g, n) -> Share(g, "$n sayfa (%${n * 100 / total})", n.toFloat() / total, Color(c.color)) }
        }
    }
}

@Composable
fun Share(label: String, value: String, fraction: Float, color: Color) {
    Text("$label: $value")
    LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth().height(10.dp), color = color)
}
