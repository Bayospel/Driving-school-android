package com.eu.drivingschool.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.eu.drivingschool.data.Book
import com.eu.drivingschool.ui.PortalState
import kotlin.math.roundToInt

/** Chapters are ticked in reading order; progress is chapters read over total. */
@Composable
fun BooksScreen(state: PortalState, onRead: (Book, Int) -> Unit) {
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { Text("Highway Code and manuals", style = MaterialTheme.typography.headlineSmall) }
        state.error?.let { item { Text(it, color = MaterialTheme.colorScheme.error) } }
        if (state.books.isEmpty()) {
            item { Text(if (state.loading) "Loading..." else "No books published yet") }
        }
        items(state.books, key = { it.id }) { book ->
            val progress = state.progress[book.id] ?: 0f
            val read = (progress * book.chapters.size).roundToInt()
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(book.title, style = MaterialTheme.typography.titleMedium)
                    Text("${book.category}  •  ${(progress * 100).roundToInt()}% read")
                    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                    if (book.description.isNotBlank()) Text(book.description)
                    book.chapters.forEachIndexed { index, chapter ->
                        val done = index < read
                        Row(
                            Modifier.fillMaxWidth()
                                .clickable { onRead(book, if (done) index else index + 1) }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = done, onCheckedChange = null)
                            Text("${index + 1}. $chapter", Modifier.padding(start = 12.dp))
                        }
                    }
                }
            }
        }
    }
}
