package mv.mns.ngo.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp

/**
 * A page for long lists: like [Page], but only the rows near what is on screen are built, as in
 * WhatsApp and Telegram, so scrolling stays quick however long the list grows. Everything on the
 * page goes in as [block]s and [rowsInSection], which look the same as on [Page].
 * Tried first on History (owner, 2026-10-25); kept only if TalkBack and Jieshuo read it as well.
 */
@Composable
fun LazyPage(
    top: (@Composable ColumnScope.() -> Unit)? = null,
    content: LazyListScope.() -> Unit
) {
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
            Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                if (top != null) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerHighest)
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth(),
                            content = top
                        )
                    }
                }
                LazyColumn(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = if (top != null) 16.dp else 24.dp),
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    content = content
                )
            }
        }
    }
}

/** One part of a [LazyPage] (a heading, a line of text, a button), spaced like [Page]'s parts. */
fun LazyListScope.block(key: Any? = null, content: @Composable ColumnScope.() -> Unit) {
    item(key = key) {
        Column(Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(bottom = 12.dp), content = content)
    }
}

/**
 * Rows that look like one [Section] (rounded group with dividers), each built only when near the
 * screen. [key] gives each row a lasting identity, so a live update never moves focus to another
 * row.
 */
fun <T> LazyListScope.rowsInSection(items: List<T>, key: (Int, T) -> String, row: @Composable ColumnScope.(T) -> Unit) {
    itemsIndexed(items, key = { index, item -> key(index, item) }) { index, item ->
        val first = index == 0
        val last = index == items.lastIndex
        val shape = RoundedCornerShape(
            topStart = if (first) 20.dp else 0.dp, topEnd = if (first) 20.dp else 0.dp,
            bottomStart = if (last) 20.dp else 0.dp, bottomEnd = if (last) 20.dp else 0.dp
        )
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
            Column(
                Modifier.widthIn(max = 640.dp).fillMaxWidth()
                    .padding(bottom = if (last) 12.dp else 0.dp)
                    .clip(shape).background(MaterialTheme.colorScheme.surfaceContainerHighest, shape)
            ) {
                if (!first) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                row(item)
            }
        }
    }
}
