package com.ailem.okuma

import android.app.DatePickerDialog
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter

fun show(day: Long): String = LocalDate.ofEpochDay(day).format(DateTimeFormatter.ofPattern("dd.MM.yyyy"))

@Composable
fun Item(title: String, sub: String, color: Color = Color.Unspecified, editLabel: String = "Düzenle",
         confirm: Boolean = false, onClick: () -> Unit = {}, onEdit: () -> Unit) {
    var ask by remember { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth().padding(bottom = 12.dp).clickable(onClick = onClick)) {
        Column(Modifier.padding(16.dp)) {
            Text(title, color = color, style = MaterialTheme.typography.titleLarge)
            Text(sub)
            TextButton(onClick = { if (confirm) ask = true else onEdit() }) { Text(editLabel) }
        }
    }
    if (ask) AlertDialog(onDismissRequest = { ask = false }, title = { Text("Silinsin mi?") },
        confirmButton = { TextButton(onClick = { ask = false; onEdit() }) { Text("Sil") } },
        dismissButton = { TextButton(onClick = { ask = false }) { Text("Vazgeç") } })
}

@Composable
fun Form(title: String, onDismiss: () -> Unit, onSave: () -> Unit, content: @Composable ColumnScope.() -> Unit) =
    AlertDialog(onDismissRequest = onDismiss, title = { Text(title) },
        text = { Column(Modifier.verticalScroll(rememberScrollState()), content = content) },
        confirmButton = { Button(onClick = onSave) { Text("Kaydet") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Vazgeç") } })

@Composable
fun Field(label: String, value: String, number: Boolean = false, onChange: (String) -> Unit) =
    OutlinedTextField(value, { onChange(if (number) it.filter(Char::isDigit).take(5) else it) }, Modifier.fillMaxWidth(),
        label = { Text(label) }, keyboardOptions = KeyboardOptions(keyboardType = if (number) KeyboardType.Number else KeyboardType.Text))

@Composable
fun <T> Chips(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) =
    Row(Modifier.horizontalScroll(rememberScrollState())) {
        options.forEach { (value, label) ->
            FilterChip(selected == value, { onSelect(value) }, { Text(label) }, Modifier.padding(end = 8.dp))
        }
    }

@Composable
fun ChildForm(dao: ReadingDao, old: Child?, close: () -> Unit) {
    var name by remember { mutableStateOf(old?.name ?: "") }
    var year by remember { mutableStateOf(old?.birthYear?.toString() ?: "") }
    var grade by remember { mutableStateOf(old?.grade ?: "") }
    var color by remember { mutableStateOf(old?.color ?: 0xFF1E88E5) }
    var goal by remember { mutableStateOf(old?.goal?.toString() ?: "20") }
    var minutes by remember { mutableStateOf(old?.goalInMinutes ?: false) }
    var error by remember { mutableStateOf("") }
    var ask by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    Form(if (old == null) "Yeni çocuk" else "Profili düzenle", close, {
        val y = year.toIntOrNull() ?: 0
        if (name.isBlank() || y !in 2000..LocalDate.now().year) error = "Ad ve geçerli bir doğum yılı girin."
        else scope.launch {
            dao.save(Child(old?.id ?: 0, name.trim(), y, grade.trim(), color, goal.toIntOrNull() ?: 0, minutes)); close()
        }
    }) {
        Field("Ad Soyad / takma ad", name) { name = it }
        Field("Doğum yılı", year, true) { year = it }
        Field("Sınıf (ör. 2. Sınıf)", grade) { grade = it }
        Text("Profil rengi")
        Chips(listOf(0xFF1E88E5 to "Mavi", 0xFFE91E63 to "Pembe", 0xFF43A047 to "Yeşil", 0xFFFB8C00 to "Turuncu", 0xFF8E24AA to "Mor"), color) { color = it }
        Field("Günlük hedef (0 = yok)", goal, true) { goal = it }
        Chips(listOf(false to "Sayfa", true to "Dakika"), minutes) { minutes = it }
        Text(error, color = MaterialTheme.colorScheme.error)
        if (old != null) TextButton(onClick = { if (ask) scope.launch { dao.delete(old); close() } else ask = true }) {
            Text(if (ask) "Tüm kayıtlarıyla silmek için tekrar dokunun" else "Profili sil")
        }
    }
}

@Composable
fun BookForm(dao: ReadingDao, childId: Long, old: Book?, saved: (Long) -> Unit, close: () -> Unit) {
    var title by remember { mutableStateOf(old?.title ?: "") }
    var author by remember { mutableStateOf(old?.author ?: "") }
    var total by remember { mutableStateOf(old?.totalPages?.toString() ?: "") }
    var genre by remember { mutableStateOf(old?.genre ?: "Hikaye") }
    var start by remember { mutableStateOf(old?.startDate ?: LocalDate.now().toEpochDay()) }
    var dropped by remember { mutableStateOf(old?.status == BIRAKILDI) }
    var error by remember { mutableStateOf("") }
    var ask by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    Form(if (old == null) "Yeni kitap" else "Kitabı düzenle", close, {
        val t = total.toIntOrNull() ?: 0
        if (title.isBlank() || t <= 0) error = "Kitap adı ve toplam sayfa gerekli."
        else scope.launch {
            val book = (old ?: Book(childId = childId, title = "", author = "", totalPages = t, genre = genre, startDate = start))
                .copy(title = title.trim(), author = author.trim(), totalPages = t, genre = genre, startDate = start,
                    status = if (dropped) BIRAKILDI else OKUNUYOR)
            val id = dao.save(book)
            if (old != null) dao.refresh(old.id) else saved(id)
            close()
        }
    }) {
        Field("Kitap adı", title) { title = it }
        Field("Yazar", author) { author = it }
        Field("Toplam sayfa", total, true) { total = it }
        Chips(listOf("Hikaye", "Roman", "Bilim", "Çizgi Roman", "Okul Ödevi", "Diğer").map { it to it }, genre) { genre = it }
        DateButton("Başlangıç", start) { start = it }
        if (old != null) {
            Chips(listOf(false to "Devam", true to BIRAKILDI), dropped) { dropped = it }
            TextButton(onClick = { if (ask) scope.launch { dao.delete(old); close() } else ask = true }) {
                Text(if (ask) "Okuma kayıtlarıyla silmek için tekrar dokunun" else "Kitabı sil")
            }
        }
        Text(error, color = MaterialTheme.colorScheme.error)
    }
}

@Composable
fun DateButton(label: String, day: Long, onPick: (Long) -> Unit) {
    val context = LocalContext.current
    OutlinedButton(onClick = {
        val d = LocalDate.ofEpochDay(day)
        DatePickerDialog(context, { _, y, m, dd -> onPick(LocalDate.of(y, m + 1, dd).toEpochDay()) }, d.year, d.monthValue - 1, d.dayOfMonth)
            .apply { datePicker.maxDate = System.currentTimeMillis() }.show()
    }, modifier = Modifier.fillMaxWidth()) { Text("$label: ${show(day)}") }
}

@Composable
fun RecordForm(dao: ReadingDao, child: Child, books: List<Book>, close: () -> Unit) {
    var date by remember { mutableStateOf(LocalDate.now().toEpochDay()) }
    var bookId by remember { mutableStateOf(books.firstOrNull { it.status == OKUNUYOR }?.id ?: 0L) }
    var from by remember { mutableStateOf("") }
    var to by remember { mutableStateOf("") }
    var count by remember { mutableStateOf("") }
    var minutes by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var stars by remember { mutableStateOf(0) }
    var error by remember { mutableStateOf("") }
    var newBook by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val book = books.find { it.id == bookId }
    Form("Okuma ekle", close, {
        val n = count.toIntOrNull()
        val s = from.toIntOrNull() ?: ((book?.currentPage ?: 0) + 1)
        val e = to.toIntOrNull() ?: n?.let { s + it - 1 }
        if (book == null) error = "Bir kitap seçin."
        else if (e == null || s < 1 || e < s || e > book.totalPages) error = "Sayfaları kontrol edin (en fazla ${book.totalPages})."
        else if (!saving) {
            saving = true
            scope.launch { dao.addRecord(Record(0, book.id, date, s, e, minutes.toIntOrNull() ?: 0, note.trim(), stars)); close() }
        }
    }) {
        DateButton("Tarih", date) { date = it }
        Chips(books.map { it.id to it.title }, bookId) { bookId = it }
        TextButton(onClick = { newBook = true }) { Text("+ Yeni kitap") }
        book?.let { Text("Kaldığı sayfa: ${it.currentPage} / ${it.totalPages}") }
        Field("Başlangıç sayfası (boşsa kaldığı yerden)", from, true) { from = it }
        Field("Bitiş sayfası", to, true) { to = it; count = "" }
        Field("veya okunan sayfa sayısı", count, true) { count = it; to = "" }
        Field("Süre (dakika, isteğe bağlı)", minutes, true) { minutes = it }
        Field("Not", note) { note = it }
        Chips((1..5).map { it to "$it★" }, stars) { stars = it }
        Text(error, color = MaterialTheme.colorScheme.error)
    }
    if (newBook) BookForm(dao, child.id, null, { bookId = it }) { newBook = false }
}
