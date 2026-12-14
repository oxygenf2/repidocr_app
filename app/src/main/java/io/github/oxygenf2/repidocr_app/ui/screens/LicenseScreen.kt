package io.github.oxygenf2.repidocr_app.ui.screens

import androidx.annotation.StringRes
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.oxygenf2.repidocr_app.R
import io.github.oxygenf2.repidocr_app.ui.components.FieldButton
import io.github.oxygenf2.repidocr_app.ui.components.FieldTopBar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The bundled legal text is generated from the root LICENSE at build time. */
@Composable
fun LicenseScreen(onClose: () -> Unit) {
    var showThirdParty by rememberSaveable { mutableStateOf(false) }
    var showFullText by rememberSaveable { mutableStateOf(false) }
    val scrollState = rememberLazyListState()
    if (showThirdParty) {
        ThirdPartyLicensesScreen(onClose = { showThirdParty = false })
        return
    }
    BackHandler(onBack = onClose)
    val assets = LocalContext.current.assets
    val license by produceState<Result<List<String>>?>(null, assets) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                assets.open("licenses/AGPL-3.0-only.txt").bufferedReader().use {
                    it.readText().replace("\r\n", "\n").split("\n\n")
                }
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        FieldTopBar(title = stringResource(R.string.license_title), onBack = onClose)
        LazyColumn(
            state = scrollState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            item { LicenseSection(R.string.license_project_title, R.string.license_project_info) }
            item { LicenseSection(R.string.license_rights_title, R.string.license_rights_info) }
            item { LicenseSection(R.string.license_warranty_title, R.string.license_warranty_info) }
            item { LicenseSection(R.string.license_third_party_title, R.string.license_third_party_info) }
            item {
                FieldButton(
                    R.string.license_third_party_open,
                    { showThirdParty = true },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item {
                Text(
                    stringResource(R.string.license_summary_note),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            item {
                FieldButton(
                    if (showFullText) R.string.license_hide_full_text else R.string.license_show_full_text,
                    { showFullText = !showFullText },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (showFullText) {
                val loaded = license
                when {
                    loaded == null -> item { Text(stringResource(R.string.license_loading)) }
                    loaded.isFailure -> item { Text(stringResource(R.string.license_load_failed)) }
                    else -> itemsIndexed(loaded.getOrThrow()) { _, paragraph ->
                        SelectionContainer {
                            Text(
                                paragraph,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp,
                                lineHeight = 19.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LicenseSection(@StringRes title: Int, @StringRes body: Int) {
    Column {
        Text(
            stringResource(title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            stringResource(body),
            modifier = Modifier.padding(top = 8.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
