@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.subwaylite.au.ui.screens

import android.content.Intent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.subwaylite.au.data.NoteItem
import com.subwaylite.au.data.PreferencesStore
import java.util.UUID

@Composable
fun NotesScreen(prefs: PreferencesStore) {
    val context = LocalContext.current
    var notes by remember { mutableStateOf(prefs.loadNotes()) }
    var showEditor by remember { mutableStateOf(false) }
    var draftTitle by remember { mutableStateOf("") }
    var draftContent by remember { mutableStateOf("") }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(onClick = {
                draftTitle = ""
                draftContent = ""
                showEditor = true
            }) {
                Icon(Icons.Default.Add, contentDescription = "新建备忘录")
            }
        }
    ) { padding ->
        if (notes.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text("暂无出行备忘录，点右下角 + 记录换乘/车厢/出入口", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
                contentPadding = PaddingValues(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(notes, key = { it.id }) { note ->
                    ElevatedCard(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text(note.title.ifBlank { "出行备忘" }, fontWeight = FontWeight.Bold)
                                Row {
                                    IconButton(onClick = {
                                        val share = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_SUBJECT, note.title)
                                            putExtra(Intent.EXTRA_TEXT, "${note.title}\n${note.content}")
                                        }
                                        context.startActivity(Intent.createChooser(share, "分享备忘录"))
                                    }) {
                                        Icon(Icons.Default.Share, contentDescription = "分享")
                                    }
                                    IconButton(onClick = {
                                        notes = notes.filterNot { it.id == note.id }
                                        prefs.saveNotes(notes)
                                    }) {
                                        Icon(Icons.Default.Delete, contentDescription = "删除")
                                    }
                                }
                            }
                            Text(note.content, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
    }

    if (showEditor) {
        AlertDialog(
            onDismissRequest = { showEditor = false },
            title = { Text("新建出行备忘") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = draftTitle, onValueChange = { draftTitle = it }, label = { Text("标题（如：国贸换乘）") }, singleLine = true)
                    OutlinedTextField(value = draftContent, onValueChange = { draftContent = it }, label = { Text("内容") }, minLines = 3)
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (draftTitle.isNotBlank() || draftContent.isNotBlank()) {
                        val item = NoteItem(UUID.randomUUID().toString(), draftTitle.trim(), draftContent.trim(), System.currentTimeMillis())
                        notes = listOf(item) + notes
                        prefs.saveNotes(notes)
                    }
                    showEditor = false
                }) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { showEditor = false }) { Text("取消") }
            }
        )
    }
}
