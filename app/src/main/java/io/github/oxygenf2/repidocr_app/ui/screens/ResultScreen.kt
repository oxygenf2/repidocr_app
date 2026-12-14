package io.github.oxygenf2.repidocr_app.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.oxygenf2.repidocr_app.R
import io.github.oxygenf2.repidocr_app.ocr.OcrBlock
import io.github.oxygenf2.repidocr_app.ui.AppViewModel
import io.github.oxygenf2.repidocr_app.ui.OpenedResult
import io.github.oxygenf2.repidocr_app.ui.components.FieldButton
import io.github.oxygenf2.repidocr_app.ui.components.FieldHeadline
import io.github.oxygenf2.repidocr_app.ui.components.FieldIcon
import io.github.oxygenf2.repidocr_app.ui.components.FieldIconButton
import io.github.oxygenf2.repidocr_app.ui.components.FieldSheet
import io.github.oxygenf2.repidocr_app.ui.components.FieldTopBar
import io.github.oxygenf2.repidocr_app.ui.theme.fieldColors
import java.text.DateFormat
import java.util.Date

/**
 * Result page: Image (region select + tap-to-copy), Text (reading order +
 * per-block copy), Table (only when analysis supplies one — v1 shows the
 * localized no-table state). Copy/export/share per interaction spec 6.
 */
@Composable
@OptIn(ExperimentalLayoutApi::class)
fun ResultScreen(vm: AppViewModel, onEdit: () -> Unit, onClose: () -> Unit) {
    val opened by vm.opened.collectAsStateWithLifecycle()
    val data = opened ?: run {
        androidx.compose.runtime.LaunchedEffect(Unit) { onClose() }
        return
    }
    val fc = fieldColors

    var tab by remember { mutableIntStateOf(0) }
    var selectedBlock by remember(data.result.id) { mutableStateOf<Int?>(null) }
    var zoomed by remember(data.result.id) { mutableStateOf(false) }
    var showActions by remember { mutableStateOf(false) }
    var showExport by remember { mutableStateOf(false) }
    var showRestore by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }
    var copyFallback by remember { mutableStateOf<String?>(null) }

    fun copy(text: String) {
        if (!vm.copyToClipboard(text)) copyFallback = text
    }

    val exportTxt = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) {
            if (vm.exportTo(uri, json = false)) vm.toast(R.string.export_saved) else vm.toast(R.string.export_failed)
        }
    }
    val exportJson = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            if (vm.exportTo(uri, json = true)) vm.toast(R.string.export_saved) else vm.toast(R.string.export_failed)
        }
    }

    Column(Modifier.fillMaxSize()) {
        FieldTopBar(
            title = data.result.sourceName,
            subtitle = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(data.result.createdAt)),
            onBack = onClose,
            trailing = { FieldIconButton("more", R.string.result_actions) { showActions = true } },
        )

        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            FlowRow(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                FieldHeadline(stringResource(R.string.result_headline), fontSize = 30)
                Surface(shape = RoundedCornerShape(20), color = MaterialTheme.colorScheme.surfaceVariant) {
                    Text(
                        stringResource(if (data.result.saved) R.string.result_saved_badge else R.string.result_session_badge),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (!data.result.saved) {
                Text(
                    stringResource(R.string.result_history_off),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }

            // Tabs.
            val tabs = listOf(R.string.result_tab_original, R.string.result_tab_text, R.string.result_tab_table)
            TabRow(
                selectedTabIndex = tab,
                modifier = Modifier.padding(top = 12.dp),
                containerColor = Color.Transparent,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ) {
                tabs.forEachIndexed { i, res ->
                    Tab(
                        selected = tab == i,
                        onClick = { tab = i },
                        text = { Text(stringResource(res), fontSize = 13.sp) },
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            when (tab) {
                0 -> ImageTab(
                    data = data,
                    selectedBlock = selectedBlock,
                    zoomed = zoomed,
                    onSelect = { idx ->
                        selectedBlock = idx
                        copy(data.result.blocks[idx].text)
                    },
                    onToggleZoom = { zoomed = !zoomed },
                )
                1 -> TextTab(
                    data = data,
                    selectedBlock = selectedBlock,
                    onCopyBlock = { idx ->
                        selectedBlock = idx
                        copy(data.result.blocks[idx].text)
                    },
                    onEdit = onEdit,
                )
                else -> TableTab(onOpenText = { tab = 1 })
            }
        }

        // Bottom actions: copy all + export.
        Row(
            Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            FieldButton(
                R.string.result_copy_all,
                { copy(data.result.fullText) },
                icon = "copy",
                primary = true,
                enabled = data.result.fullText.isNotEmpty(),
                modifier = Modifier.weight(1f),
            )
            FieldButton(
                R.string.result_export,
                { showExport = true },
                icon = "export",
                enabled = true,
                modifier = Modifier.weight(1f),
            )
        }
    }

    // ---- sheets & fallbacks ----
    if (showActions) {
        FieldSheet(onDismiss = { showActions = false }, title = stringResource(R.string.result_actions)) {
            SheetAction(R.string.result_edit_text, "edit") { showActions = false; onEdit() }
            SheetAction(R.string.result_share, "share", enabled = data.result.fullText.isNotEmpty()) {
                showActions = false
                shareText(vm, data.result.fullText)
            }
            SheetAction(R.string.result_export, "export") { showActions = false; showExport = true }
            if (data.result.override != null) {
                SheetAction(R.string.result_restore_original, "rotate") { showActions = false; showRestore = true }
            }
            if (data.result.saved) {
                SheetAction(R.string.delete_record, "trash", danger = true) { showActions = false; showDelete = true }
            }
        }
    }
    if (showExport) {
        FieldSheet(onDismiss = { showExport = false }, title = stringResource(R.string.export_title)) {
            SheetAction(R.string.export_txt, "export") {
                showExport = false
                exportTxt.launch(data.result.sourceName.removeSuffix(".jpg").removeSuffix(".png") + ".txt")
            }
            SheetAction(R.string.export_json, "export") {
                showExport = false
                exportJson.launch(data.result.sourceName.removeSuffix(".jpg").removeSuffix(".png") + ".json")
            }
        }
    }
    if (showRestore) {
        FieldSheet(onDismiss = { showRestore = false }, title = stringResource(R.string.restore_title)) {
            Text(
                stringResource(R.string.restore_info),
                fontSize = 12.sp,
                lineHeight = 18.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 12.dp),
            )
            FieldButton(R.string.action_confirm, {
                showRestore = false
                vm.saveCorrection(null)
                selectedBlock = null
            }, primary = true, modifier = Modifier.fillMaxWidth())
        }
    }
    if (showDelete) {
        FieldSheet(onDismiss = { showDelete = false }, title = stringResource(R.string.delete_title)) {
            Text(
                stringResource(R.string.delete_info),
                fontSize = 12.sp,
                lineHeight = 18.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 12.dp),
            )
            FieldButton(R.string.delete_record, {
                showDelete = false
                vm.deleteOpenedRecord()
            }, primary = true, modifier = Modifier.fillMaxWidth())
        }
    }
    copyFallback?.let { text ->
        FieldSheet(onDismiss = { copyFallback = null }, title = stringResource(R.string.copy_preview_title)) {
            Text(
                stringResource(R.string.copy_fallback_info),
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 10.dp),
            )
            SelectionBox(text)
        }
    }
}

/** Image tab: original bitmap + detection rects; tap a region to copy it. */
@Composable
private fun ImageTab(
    data: OpenedResult,
    selectedBlock: Int?,
    zoomed: Boolean,
    onSelect: (Int) -> Unit,
    onToggleZoom: () -> Unit,
) {
    val fc = fieldColors
    Column {
        val selectedColor = MaterialTheme.colorScheme.secondary
        val defaultColor = Color(0xFF465ABE)
        Surface(shape = RoundedCornerShape(16.dp), color = fc.viewer, modifier = Modifier.fillMaxWidth()) {
            if (data.image != null) {
                val imgW = (data.sourceWidth.takeIf { it > 0 } ?: data.image.width).toFloat()
                val imgH = (data.sourceHeight.takeIf { it > 0 } ?: data.image.height).toFloat()
                val scale = graphicsScale(zoomed)
                Box(
                    Modifier
                        .fillMaxWidth()
                        .graphicsLayer { this.scaleX = scale; this.scaleY = scale }
                ) {
                    Image(
                        bitmap = data.image.asImageBitmap(),
                        contentDescription = data.result.sourceName,
                        modifier = Modifier.fillMaxWidth(),
                        contentScale = androidx.compose.ui.layout.ContentScale.FillWidth,
                    )
                    // Overlay aligned with the bitmap: use aspectRatio so the
                    // canvas matches image proportions exactly.
                    Canvas(
                        Modifier
                            .aspectRatio(imgW / imgH)
                            .pointerInput(data.result.id, data.result.blocks) {
                                detectTapGestures { offset ->
                                    val x = offset.x / size.width * imgW
                                    val y = offset.y / size.height * imgH
                                    // Smallest containing block wins (spec 6).
                                    val hit = data.result.blocks
                                        .withIndex()
                                        .filter { (_, b) -> contains(b, x, y) }
                                        .minByOrNull { (_, b) -> b.rect.w * b.rect.h }
                                    hit?.let { (idx, _) -> onSelect(idx) }
                                }
                            }
                    ) {
                        val sx = size.width / imgW
                        val sy = size.height / imgH
                        data.result.blocks.forEachIndexed { idx, block ->
                            val r = block.rect
                            val cx = r.cx * sx
                            val cy = r.cy * sy
                            val hw = r.w * sx * 0.5f
                            val hh = r.h * sy * 0.5f
                            val color = if (idx == selectedBlock) selectedColor else defaultColor
                            rotate(r.angle * 180f / kotlin.math.PI.toFloat(), pivot = Offset(cx, cy)) {
                                drawRect(
                                    color = color,
                                    topLeft = Offset(cx - hw, cy - hh),
                                    size = androidx.compose.ui.geometry.Size(hw * 2, hh * 2),
                                    style = Stroke(width = if (idx == selectedBlock) 4f else 2.5f),
                                )
                            }
                        }
                    }
                }
            } else {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(220.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(stringResource(R.string.cd_snapshot), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        Text(
            stringResource(R.string.result_select_hint),
            modifier = Modifier.padding(top = 12.dp),
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        selectedBlock?.let { idx ->
            if (idx < data.result.blocks.size) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                ) {
                    Column(Modifier.padding(12.dp)) {
                        Text(
                            stringResource(R.string.result_selected_region),
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            data.result.blocks[idx].text,
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
            }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            horizontalArrangement = Arrangement.End,
        ) {
            FieldIconButton(
                "zoom",
                if (zoomed) R.string.result_reset_zoom else R.string.result_zoom,
                onToggleZoom,
            )
        }
    }
}

private fun graphicsScale(zoomed: Boolean) = if (zoomed) 1.4f else 1f

private fun contains(block: OcrBlock, x: Float, y: Float): Boolean {
    val r = block.rect
    // Axis-aligned approximation for tap testing (rotated taps still resolve
    // via the smallest-containing rule in the common landscape case).
    return kotlin.math.abs(x - r.cx) <= r.w / 2 + 8 && kotlin.math.abs(y - r.cy) <= r.h / 2 + 8
}

/** Text tab: reading-order blocks with per-block copy of the ORIGINAL text. */
@Composable
private fun TextTab(
    data: OpenedResult,
    selectedBlock: Int?,
    onCopyBlock: (Int) -> Unit,
    onEdit: () -> Unit,
) {
    Column {
        if (data.result.override != null) {
            Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(10.dp)) {
                Text(
                    stringResource(R.string.result_corrected_badge),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            SelectionBox(data.result.override)
            Text(
                stringResource(R.string.result_original_note),
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 8.dp),
            )
        } else {
            data.result.blocks.forEachIndexed { idx, block ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Text(
                        "%02d".format(idx + 1),
                        fontSize = 10.sp,
                        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                    Text(
                        block.text,
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 8.dp),
                        fontSize = if (idx == 0) 20.sp else 14.sp,
                        lineHeight = if (idx == 0) 28.sp else 22.sp,
                        fontWeight = if (idx == 0) FontWeight.Medium else FontWeight.Normal,
                    )
                    FieldIconButton("copy", R.string.result_region_copy) { onCopyBlock(idx) }
                }
            }
        }
        Text(
            stringResource(
                R.string.result_blocks_meta,
                data.result.blocks.size,
                data.result.fullText.length,
            ),
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp),
        )
        androidx.compose.material3.TextButton(onClick = onEdit) {
            Text(stringResource(R.string.result_edit_text) + " →", color = MaterialTheme.colorScheme.secondary)
        }
    }
}

/** Table tab: v1 shows the localized no-table state (spec 6.3). */
@Composable
private fun TableTab(onOpenText: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        Text(
            stringResource(R.string.result_no_table),
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 24.dp),
        )
        androidx.compose.material3.TextButton(onClick = onOpenText) {
            Text(stringResource(R.string.result_open_text_tab) + " →", color = MaterialTheme.colorScheme.secondary)
        }
    }
}

/** Small selectable text surface used by copy fallback and corrections. */
@Composable
fun SelectionBox(text: String) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        androidx.compose.foundation.text.selection.SelectionContainer {
            Text(
                text,
                modifier = Modifier.padding(12.dp),
                fontSize = 13.sp,
                lineHeight = 19.sp,
            )
        }
    }
}

@Composable
private fun SheetAction(labelRes: Int, icon: String, enabled: Boolean = true, danger: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FieldIcon(
            icon,
            tint = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            stringResource(labelRes),
            modifier = Modifier.padding(start = 14.dp),
            fontSize = 14.sp,
            color = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        )
    }
}

private fun shareText(vm: AppViewModel, text: String) {
    val context = vm.getApplication<android.app.Application>()
    val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(android.content.Intent.EXTRA_TEXT, text)
    }
    context.startActivity(android.content.Intent.createChooser(intent, null))
}
