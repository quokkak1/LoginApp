package com.example.loginapp.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.loginapp.data.Todo
import com.example.loginapp.data.TodoRepository
import androidx.compose.ui.text.style.TextDecoration

@Composable
fun DashboardScreen(
    uid: String,
    email: String,
    todoRepository: TodoRepository,
    onLogout: () -> Unit
) {
    // PERUBAHAN PENTING dibanding versi lokal:
    // dulu kita memegang mutableStateListOf dan mengubahnya sendiri.
    // Sekarang sumber kebenaran ada di Firestore. Kita cukup menampung
    // kiriman terbaru dari listener, dalam bentuk List biasa.
    var todos by remember { mutableStateOf<List<Todo>>(emptyList()) }

    // false sampai data pertama datang dari server (untuk teks "Memuat...")
    var isLoaded by remember { mutableStateOf(false) }

    var errorMessage by remember { mutableStateOf("") }
    var newTitle by rememberSaveable { mutableStateOf("") }

    // Satu fungsi untuk menampilkan pesan error dari semua operasi
    val showError: (String) -> Unit = { message -> errorMessage = message }

    // null = dialog tertutup, berisi Todo = dialog terbuka untuk tugas itu
    var todoToDelete by remember { mutableStateOf<Todo?>(null) }

    var todoToEdit by remember { mutableStateOf<Todo?>(null) }

    // DisposableEffect: kode "efek samping" yang terikat pada siklus hidup tampilan.
    // - Blok utama berjalan saat tampilan MUNCUL  -> mulai berlangganan data.
    // - onDispose berjalan saat tampilan HILANG   -> batalkan langganan.
    // Tanpa onDispose, listener tetap hidup setelah logout dan menimbulkan error.
    // (uid) = kunci: jika uid berganti, efek dijalankan ulang.
    DisposableEffect(uid) {
        val registration = todoRepository.listen(
            uid = uid,
            onChange = { list ->
                todos = list          // ganti isi dengan data terbaru
                isLoaded = true
            },
            onError = { message ->
                errorMessage = message
                isLoaded = true
            }
        )

        onDispose { registration.remove() }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Selamat datang, $email!",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onLogout) {
                Text("Logout")
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = "${todos.count { it.isDone }} dari ${todos.size} tugas selesai",
            style = MaterialTheme.typography.bodyMedium
        )

        if (errorMessage.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(text = errorMessage, color = MaterialTheme.colorScheme.error)
            TextButton(onClick = { errorMessage = "" }) {
                Text("Tutup")
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // ===== CREATE =====
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = newTitle,
                onValueChange = { newTitle = it },
                label = { Text("Tugas baru") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )

            Spacer(modifier = Modifier.width(8.dp))

            Button(
                onClick = {
                    if (newTitle.isNotBlank()) {
                        // Kita TIDAK menambah ke list sendiri.
                        // Cukup kirim ke Firestore, lalu listener di atas
                        // otomatis mengirim list terbaru (termasuk tugas ini).
                        todoRepository.add(uid, newTitle.trim(), showError)
                        newTitle = ""
                    }
                }
            ) {
                Text("Tambah")
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // ===== READ =====
        // when tanpa argumen: kondisi diperiksa dari atas, yang pertama benar dipakai
        when {
            !isLoaded -> Text("Memuat data...")
            todos.isEmpty() -> Text("Belum ada tugas. Tambahkan tugas pertamamu!")
            else -> LazyColumn {
                items(todos, key = { it.id }) { todo ->
                    TodoItem(
                        todo = todo,
                        onToggle = {
                            todoRepository.setDone(uid, todo.id, !todo.isDone, showError)
                        },
                        onEdit = { todoToEdit = todo },
                        onDelete = { todoToDelete = todo }
                    )
                }
            }
        }
    }

    // ===== Dialog edit judul =====
    todoToEdit?.let { target ->
        EditTodoDialog(
            initialTitle = target.title,
            onDismiss = { todoToEdit = null },
            onSave = { updatedTitle ->
                todoRepository.updateTitle(uid, target.id, updatedTitle, showError)
                todoToEdit = null
            }
        )
    }

    // ===== Dialog konfirmasi hapus =====
    todoToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { todoToDelete = null },
            title = { Text("Hapus tugas?") },
            text = { Text("\"${target.title}\" akan dihapus permanen.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        todoRepository.delete(uid, target.id, showError)
                        todoToDelete = null
                    }
                ) {
                    Text("Hapus")
                }
            },
            dismissButton = {
                TextButton(onClick = { todoToDelete = null }) {
                    Text("Batal")
                }
            }
        )
    }
}

@Composable
fun TodoItem(todo: Todo, onToggle: () -> Unit, onDelete: () -> Unit, onEdit: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = todo.isDone,
                onCheckedChange = { onToggle() }
            )

            Text(
                text = todo.title,
                modifier = Modifier.weight(1f),
                textDecoration = if (todo.isDone) TextDecoration.LineThrough else TextDecoration.None
            )

            TextButton(onClick = onEdit) { Text("Edit") }

            TextButton(onClick = onDelete) { Text("Hapus") }
        }
    }
}

@Composable
fun EditTodoDialog(
    initialTitle: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    // Teks yang sedang diketik, diawali dengan judul lama
    var title by remember { mutableStateOf(initialTitle) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit tugas") },
        text = {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Judul tugas") },
                singleLine = true
            )
        },
        confirmButton = {
            TextButton(
                onClick = {
                    // judul kosong tidak boleh disimpan
                    if (title.isNotBlank()) {
                        onSave(title.trim())
                    }
                }
            ) {
                Text("Simpan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}