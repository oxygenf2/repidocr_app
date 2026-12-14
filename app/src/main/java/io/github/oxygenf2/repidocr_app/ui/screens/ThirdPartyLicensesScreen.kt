package io.github.oxygenf2.repidocr_app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.oxygenf2.repidocr_app.R
import io.github.oxygenf2.repidocr_app.ui.components.FieldTopBar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

private const val NOTICE_ROOT = "licenses/third-party/"

private data class NoticeEntry(
    val id: String,
    val name: String,
    val license: String,
    val source: String,
    val debugOnly: Boolean,
    val documents: List<Pair<String, String>>,
)

@Composable
fun ThirdPartyLicensesScreen(onClose: () -> Unit) {
    val assets = LocalContext.current.assets
    val catalog by produceState<Result<List<NoticeEntry>>?>(null, assets) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val root = assets.open(NOTICE_ROOT + "catalog.json").bufferedReader().use { JSONObject(it.readText()) }
                val entries = root.getJSONArray("artifacts")
                List(entries.length()) { index ->
                    val entry = entries.getJSONObject(index)
                    val licenses = entry.getJSONArray("licenses")
                    val documents = entry.getJSONArray("documents")
                    NoticeEntry(
                        id = entry.getString("id"),
                        name = entry.getString("name"),
                        license = List(licenses.length()) { licenses.getJSONObject(it).getString("name") }.joinToString(", "),
                        source = entry.getString("source"),
                        debugOnly = entry.getString("scope") == "debug only",
                        documents = List(documents.length()) {
                            val doc = documents.getJSONObject(it)
                            doc.getString("name") to doc.getString("path")
                        },
                    )
                }
            }
        }
    }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    val scrollState = rememberLazyListState()
    val selected = catalog?.getOrNull()?.find { it.id == selectedId }
    if (selected != null) {
        NoticeReader(selected, onClose = { selectedId = null })
        return
    }
    BackHandler(onBack = onClose)
    Column(Modifier.fillMaxSize()) {
        FieldTopBar(stringResource(R.string.license_third_party_catalog_title), onBack = onClose)
        LazyColumn(
            state = scrollState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text(
                    stringResource(R.string.license_third_party_catalog_info),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            val loaded = catalog
            when {
                loaded == null -> item { Text(stringResource(R.string.license_loading)) }
                loaded.isFailure -> item { Text(stringResource(R.string.license_load_failed)) }
                else -> items(loaded.getOrThrow(), key = { it.id }) { entry ->
                    Surface(
                        onClick = { selectedId = entry.id },
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = MaterialTheme.shapes.medium,
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(entry.name, style = MaterialTheme.typography.titleSmall)
                            Text(entry.license, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                stringResource(if (entry.debugOnly) R.string.license_scope_debug else R.string.license_scope_bundled),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NoticeReader(entry: NoticeEntry, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    val assets = LocalContext.current.assets
    val text by produceState<Result<List<String>>?>(null, entry.id, assets) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                entry.documents.flatMap { (name, path) ->
                    val body = assets.open(NOTICE_ROOT + path).bufferedReader().use { it.readText() }
                    listOf(name) + body.replace("\r\n", "\n").split("\n\n")
                }
            }
        }
    }
    Column(Modifier.fillMaxSize()) {
        FieldTopBar(stringResource(R.string.license_notices_title), onBack = onClose)
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item { Text(entry.name, style = MaterialTheme.typography.titleMedium) }
            item { Text(entry.license, style = MaterialTheme.typography.bodyMedium) }
            item {
                SelectionContainer {
                    Text(entry.source, style = MaterialTheme.typography.bodySmall)
                }
            }
            val loaded = text
            when {
                loaded == null -> item { Text(stringResource(R.string.license_loading)) }
                loaded.isFailure -> item { Text(stringResource(R.string.license_load_failed)) }
                else -> items(loaded.getOrThrow()) { paragraph ->
                    SelectionContainer {
                        Text(paragraph, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}
