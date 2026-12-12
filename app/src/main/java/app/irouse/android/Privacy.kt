package app.irouse.android

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/** Read the mainland store notice without a network connection or a WebView. */
@Composable
internal fun PrivacyButton() {
    var open by rememberSaveable { mutableStateOf(false) }
    TextButton(onClick = { open = true }, modifier = Modifier.heightIn(min = 48.dp)) {
        Text(stringResource(R.string.privacy_policy), style = MaterialTheme.typography.titleMedium)
    }
    if (!open) return
    val context = LocalContext.current
    val credit = stringResource(R.string.copyright_credit)
    val blocks = remember(context, credit) {
        context.assets.open("privacy-zh-CN.txt").bufferedReader().use { it.readText() }.trim()
            .removeSuffix(credit).trimEnd().split("\n\n")
    }
    val intro = blocks.first().lines()
    Dialog(onDismissRequest = { open = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.widthIn(max = 620.dp).fillMaxWidth().padding(16.dp).fillMaxHeight(.91f),
            shape = androidx.compose.foundation.shape.RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
        ) {
            Column {
                Row(
                    Modifier.fillMaxWidth().padding(start = 20.dp, end = 10.dp, top = 8.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(intro[0], Modifier.weight(1f).semantics { heading() },
                        style = MaterialTheme.typography.titleLarge)
                    TextButton(onClick = { open = false }) { Text(stringResource(R.string.close)) }
                }
                GroupLine()
                SelectionContainer(Modifier.weight(1f)) {
                    LazyColumn(
                        Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(20.dp),
                        verticalArrangement = Arrangement.spacedBy(20.dp),
                    ) {
                        item { Caption(intro[1]) }
                        item { Text(intro.drop(2).joinToString("\n"), style = MaterialTheme.typography.bodyLarge) }
                        items(blocks.size - 1) { index ->
                            val lines = blocks[index + 1].lines()
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                val title = lines.first().takeIf { it.matches(Regex("^[一二三四五六七八九十]+、.+")) }
                                if (title != null) {
                                    Text(title, Modifier.semantics { heading() },
                                        style = MaterialTheme.typography.titleMedium)
                                }
                                for (paragraph in lines.drop(if (title == null) 0 else 1)) {
                                    Text(paragraph, style = MaterialTheme.typography.bodyLarge)
                                }
                            }
                        }
                        item {
                            androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Spacer(Modifier.height(14.dp))
                            CopyrightLine()
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun CopyrightLine() {
    Text(
        stringResource(R.string.copyright_credit),
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
    )
}
