package io.github.oxygenf2.repidocr_app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.oxygenf2.repidocr_app.R
import io.github.oxygenf2.repidocr_app.data.HistoryEntry
import io.github.oxygenf2.repidocr_app.ui.AppViewModel
import io.github.oxygenf2.repidocr_app.ui.components.FieldButton
import io.github.oxygenf2.repidocr_app.ui.components.FieldHeadline
import io.github.oxygenf2.repidocr_app.ui.components.FieldIcon
import io.github.oxygenf2.repidocr_app.ui.components.FieldIconButton
import io.github.oxygenf2.repidocr_app.ui.components.FieldSheet
import io.github.oxygenf2.repidocr_app.ui.components.FieldTopBar
import io.github.oxygenf2.repidocr_app.ui.components.NavRoot
import io.github.oxygenf2.repidocr_app.ui.components.FieldBottomNav
import java.text.DateFormat
import java.util.Calendar
import java.util.Date

/**
 * History tab: search over recognized text + saved corrections, source
 * filters, day groups. Read failure retains the previously loaded list and
 * shows a retry (spec 8) — never a fake empty state.
 */
@Composable
fun HistoryScreen(vm: AppViewModel, onOpenEntry: (HistoryEntry) -> Unit, onNavigateRoot: (NavRoot) -> Unit = {}) {
    val history by vm.history.collectAsStateWithLifecycle()

    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("all") }
    var showClear by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { vm.loadHistory() }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.nav_history),
                modifier = Modifier.weight(1f).padding(start = 12.dp),
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
            )
            FieldIconButton("trash", R.string.history_clear) { showClear = true }
        }

        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
        ) {
            FieldHeadline(stringResource(R.string.history_headline))

            if (history.error) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 10.dp),
                ) {
                    Column(Modifier.padding(12.dp)) {
                        Text(stringResource(R.string.history_read_failed), fontSize = 12.sp, lineHeight = 17.sp)
                        Text(
                            stringResource(R.string.history_retry_read),
                            color = MaterialTheme.colorScheme.secondary,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp,
                            modifier = Modifier
                                .padding(top = 6.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { vm.retryHistoryRead() }
                                .padding(vertical = 4.dp),
                        )
                    }
                }
            }

            // Search + clear affordance.
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                androidx.compose.material3.OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(stringResource(R.string.history_search_hint), fontSize = 13.sp) },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    shape = RoundedCornerShape(13.dp),
                )
                if (query.isNotEmpty()) {
                    FieldIconButton("close", R.string.history_clear_search) { query = "" }
                }
            }

            // Source filters.
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChipLabel("all", R.string.history_filter_all, filter) { filter = it }
                FilterChipLabel("CAMERA", R.string.history_filter_photos, filter) { filter = it }
                FilterChipLabel("IMPORT", R.string.history_filter_imports, filter) { filter = it }
            }

            val filtered = history.entries.filter { entry ->
                val matchesFilter = filter == "all" || entry.origin.equals(filter, ignoreCase = true)
                val haystack = (entry.blocks.joinToString(" ") { it.text } + " " + (entry.override ?: "") + " " + entry.name)
                matchesFilter && haystack.contains(query, ignoreCase = true)
            }

            if (filtered.isEmpty()) {
                Text(
                    stringResource(if (query.isNotEmpty() || filter != "all") R.string.history_no_matches else R.string.home_no_history),
                    modifier = Modifier.padding(vertical = 24.dp),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                // Day groups by local calendar date (spec 8).
                val cal = Calendar.getInstance()
                val today = cal.timeInMillis
                cal.add(Calendar.DAY_OF_YEAR, -1)
                val yesterday = cal.timeInMillis
                var lastGroup: Int? = null
                filtered.forEach { entry ->
                    val dayStart = dayStartOf(entry.createdAt)
                    val group = when {
                        dayStart >= dayStartOf(today) -> R.string.history_today
                        dayStart >= dayStartOf(yesterday) -> R.string.history_yesterday
                        else -> R.string.history_earlier
                    }
                    if (group != lastGroup) {
                        Text(
                            stringResource(group),
                            modifier = Modifier.padding(top = 16.dp, bottom = 2.dp),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        lastGroup = group
                    }
                    HistoryRow(entry, { vm.thumbnailFor(entry.id) }, onOpenEntry)
                }
                Text(
                    stringResource(R.string.history_records, filtered.size),
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .padding(top = 18.dp)
                        .fillMaxWidth(),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        }

        FieldBottomNav(current = NavRoot.HISTORY, onSelect = onNavigateRoot)
    }

    if (showClear) {
        FieldSheet(onDismiss = { showClear = false }, title = stringResource(R.string.history_clear_title)) {
            Text(
                stringResource(R.string.history_clear_info),
                fontSize = 12.sp,
                lineHeight = 18.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 12.dp),
            )
            FieldButton(R.string.action_confirm, {
                showClear = false
                vm.clearAllHistory()
            }, primary = true, modifier = Modifier.fillMaxWidth())
        }
    }
}

private fun dayStartOf(timeMillis: Long): Long {
    val cal = Calendar.getInstance()
    cal.timeInMillis = timeMillis
    cal.set(Calendar.HOUR_OF_DAY, 0)
    cal.set(Calendar.MINUTE, 0)
    cal.set(Calendar.SECOND, 0)
    cal.set(Calendar.MILLISECOND, 0)
    return cal.timeInMillis
}

@Composable
private fun FilterChipLabel(value: String, labelRes: Int, current: String, onSelect: (String) -> Unit) {
    val active = current == value
    Surface(
        onClick = { onSelect(value) },
        color = if (active) MaterialTheme.colorScheme.onSurface else Color.Transparent,
        contentColor = if (active) MaterialTheme.colorScheme.background else MaterialTheme.colorScheme.onSurfaceVariant,
        shape = RoundedCornerShape(20.dp),
        border = if (active) null else androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Text(stringResource(labelRes), modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp), fontSize = 12.sp)
    }
}
