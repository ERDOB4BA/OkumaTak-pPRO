package com.ailem.okuma

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import java.time.LocalDate

@Composable
fun App(dao: ReadingDao) {
    val kids by remember { dao.children() }.collectAsState(emptyList())
    var selectedId by remember { mutableStateOf<Long?>(null) }
    var editing by remember { mutableStateOf<Child?>(null) }
    var adding by remember { mutableStateOf(false) }
    var stats by remember { mutableStateOf(false) }
    val child = kids.find { it.id == selectedId }

    if (stats) {
        BackHandler { stats = false }
        StatsScreen(dao, kids) { stats = false }
    } else if (child == null) Scaffold(
        topBar = { TopAppBar(title = { Text("Kim okudu?") }, actions = { TextButton(onClick = { stats = true }) { Text("📊 Analiz") } }) },
        floatingActionButton = { ExtendedFloatingActionButton(onClick = { adding = true }) { Text("+ Çocuk ekle") } }
    ) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize(), contentPadding = PaddingValues(16.dp)) {
            if (kids.isEmpty()) item { Text("Başlamak için bir çocuk profili ekleyin.") }
            items(kids) { c ->
                Item("● ${c.name}", "${c.grade} · ${LocalDate.now().year - c.birthYear} yaş", Color(c.color),
                    onClick = { selectedId = c.id }, onEdit = { editing = c })
            }
        }
    } else {
        BackHandler { selectedId = null }
        ChildScreen(dao, child) { selectedId = null }
    }
    if (adding || editing != null) ChildForm(dao, editing) { adding = false; editing = null }
}

@Composable
fun ChildScreen(dao: ReadingDao, child: Child, back: () -> Unit) {
    val books by remember(child.id) { dao.books(child.id) }.collectAsState(emptyList())
    val records by remember(child.id) { dao.records(child.id) }.collectAsState(emptyList())
    var tab by remember { mutableStateOf(0) }
    var newRecord by remember { mutableStateOf(false) }
    var newBook by remember { mutableStateOf(false) }
    var editBook by remember { mutableStateOf<Book?>(null) }
    val scope = rememberCoroutineScope()
    val today = records.filter { it.date == LocalDate.now().toEpochDay() }
    val pages = today.sumOf { it.pages }
    val minutes = today.sumOf { it.minutes }
    val done = if (child.goalInMinutes) minutes else pages

    Scaffold(
        topBar = { TopAppBar(title = { Text(child.name) }, navigationIcon = { TextButton(onClick = back) { Text("‹ Geri") } }) },
        floatingActionButton = {
            ExtendedFloatingActionButton(onClick = { if (tab == 0) newRecord = true else newBook = true }) {
                Text(if (tab == 0) "+ Okuma ekle" else "+ Kitap ekle")
            }
        }
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            TabRow(selectedTabIndex = tab) {
                listOf("Okumalar", "Kitaplık").forEachIndexed { i, t -> Tab(tab == i, { tab = i }, text = { Text(t) }) }
            }
            LazyColumn(contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 96.dp)) {
                if (tab == 0) {
                    item {
                        Text("Bugün: $pages sayfa · $minutes dk", style = MaterialTheme.typography.headlineSmall)
                        if (child.goal > 0) {
                            Text("Hedef: $done / ${child.goal} ${if (child.goalInMinutes) "dakika" else "sayfa"}")
                            LinearProgressIndicator(progress = { (done.toFloat() / child.goal).coerceAtMost(1f) }, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))
                        }
                    }
                    items(records) { r ->
                        val title = books.find { it.id == r.bookId }?.title ?: ""
                        Item(title, "${show(r.date)} · s. ${r.startPage}–${r.endPage} (${r.pages} sayfa) · ${r.minutes} dk\n${"★".repeat(r.stars)} ${r.note}",
                            editLabel = "Sil", confirm = true, onEdit = { scope.launch { dao.deleteRecord(r) } })
                    }
                } else items(books) { b ->
                    Item(b.title, "${b.author} · ${b.genre}\n${b.status} · Kaldığı sayfa: ${b.currentPage}/${b.totalPages} · %${b.currentPage * 100 / b.totalPages}\nBaşlangıç: ${show(b.startDate)}" +
                        (b.endDate?.let { " · Bitiş: ${show(it)}" } ?: ""), onEdit = { editBook = b })
                }
            }
        }
    }
    if (newRecord) RecordForm(dao, child, books) { newRecord = false }
    if (newBook || editBook != null) BookForm(dao, child.id, editBook, {}) { newBook = false; editBook = null }
}
