package io.github.oxygenf2.repidocr_app.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.text.style.TextOverflow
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.oxygenf2.repidocr_app.R
import io.github.oxygenf2.repidocr_app.data.HistoryEntry
import io.github.oxygenf2.repidocr_app.ui.AppViewModel
import io.github.oxygenf2.repidocr_app.ui.EngineState
import io.github.oxygenf2.repidocr_app.ui.components.FieldBottomNav
import io.github.oxygenf2.repidocr_app.ui.components.FieldButton
import io.github.oxygenf2.repidocr_app.ui.components.FieldHeadline
import io.github.oxygenf2.repidocr_app.ui.components.FieldIcon
import io.github.oxygenf2.repidocr_app.ui.components.FieldIconButton
import io.github.oxygenf2.repidocr_app.ui.components.NavRoot
import io.github.oxygenf2.repidocr_app.ui.theme.Citron
import io.github.oxygenf2.repidocr_app.ui.theme.fieldColors
import java.text.DateFormat
import java.util.Date

/**
 * Home "Scan" root: editorial headline, paper-to-text motif, the two capture
 * entry points, privacy note and the two most recent records.
 */
@Composable
fun HomeScreen(
    vm: AppViewModel,
    engineState: EngineState,
    onCapture: () -> Unit,
    onOpenHistory: (HistoryEntry) -> Unit,
    onSettings: () -> Unit,
    onSeeAll: () -> Unit,
    onNavigateRoot: (NavRoot) -> Unit,
    onImageReady: () -> Unit,
) {
    val history by vm.history.collectAsStateWithLifecycle()
    androidx.compose.runtime.LaunchedEffect(Unit) { vm.loadHistory() }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(maxItems = 8)) { uris ->
        if (uris.isNotEmpty()) vm.onPicked(uris, onSingleReady = onImageReady)
    }

    Column(Modifier.fillMaxSize()) {
        // Top bar: wordmark + settings.
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Crop-corner logo mark.
            val logoInk = MaterialTheme.colorScheme.onSurface
            Canvas(Modifier.size(30.dp)) {
                val s = size.width
                val c = Citron
                val stroke = Stroke(width = s * 0.09f)
                fun corner(x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float) {
                    drawLine(c, Offset(x1, y1), Offset(x2, y2), stroke.width)
                    drawLine(c, Offset(x2, y2), Offset(x3, y3), stroke.width)
                }
                corner(0.02f * s, 0.2f * s, 0.02f * s, 0.02f * s, 0.2f * s, 0.02f * s)
                corner(0.8f * s, 0.02f * s, 0.98f * s, 0.02f * s, 0.98f * s, 0.2f * s)
                corner(0.98f * s, 0.8f * s, 0.98f * s, 0.98f * s, 0.8f * s, 0.98f * s)
                corner(0.2f * s, 0.98f * s, 0.02f * s, 0.98f * s, 0.02f * s, 0.8f * s)
                // "R"
                 drawLine(logoInk, Offset(0.34f * s, 0.72f * s), Offset(0.34f * s, 0.28f * s), stroke.width)
                 drawLine(logoInk, Offset(0.34f * s, 0.28f * s), Offset(0.58f * s, 0.28f * s), stroke.width)
                 drawArc(color = logoInk, startAngle = -90f, sweepAngle = 180f, useCenter = false,
                     topLeft = Offset(0.34f * s, 0.28f * s), size = Size(0.48f * s, 0.44f * s), style = stroke)
                 drawLine(logoInk, Offset(0.58f * s, 0.5f * s), Offset(0.72f * s, 0.72f * s), stroke.width)
            }
            Text(
                "repidocr",
                modifier = Modifier.padding(start = 10.dp).weight(1f),
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.6).sp,
            )
            FieldIconButton("settings", R.string.action_settings, onSettings)
        }

        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 16.dp),
        ) {
            Spacer(Modifier.height(8.dp))
            FieldHeadline(stringResource(R.string.home_headline))
            Text(
                stringResource(R.string.home_intro),
                modifier = Modifier.padding(top = 8.dp),
                fontSize = 13.sp,
                lineHeight = 19.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            CaptureMotif(Modifier.padding(top = 20.dp))

            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                FieldButton(
                    R.string.home_capture,
                    onCapture,
                    icon = "camera",
                    primary = true,
                    modifier = Modifier.weight(1f),
                )
                FieldButton(
                    R.string.home_gallery,
                    { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    icon = "gallery",
                    modifier = Modifier.weight(1f),
                )
            }

            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 14.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FieldIcon("shield", modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    stringResource(R.string.home_privacy),
                    modifier = Modifier.padding(start = 6.dp),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // Engine status line.
            val statusText = when (val state = engineState) {
                is EngineState.Ready -> stringResource(
                    R.string.home_engine_ready,
                    stringResource(backendLabel(state.backends.det)),
                )
                EngineState.Loading -> stringResource(R.string.home_engine_loading)
                is EngineState.Error -> stringResource(R.string.home_engine_unavailable, state.detail ?: "")
            }
            Text(
                statusText,
                modifier = Modifier.padding(top = 10.dp),
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 22.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(R.string.home_recent),
                    modifier = Modifier.weight(1f),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    stringResource(R.string.action_view_all) + " →",
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onSeeAll)
                        .padding(8.dp),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = fieldColors.blue,
                )
            }

            val recent = history.entries.take(2)
            if (recent.isEmpty()) {
                Text(
                    stringResource(R.string.home_no_history),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 12.dp),
                )
            } else {
                recent.forEach { entry -> HistoryRow(entry, { vm.thumbnailFor(entry.id) }, onOpenHistory) }
            }
        }

        FieldBottomNav(current = NavRoot.SCAN, onSelect = onNavigateRoot)
    }
}

@Composable
private fun backendLabel(backend: io.github.oxygenf2.repidocr_app.ocr.OcrBackend): Int = when (backend) {
    io.github.oxygenf2.repidocr_app.ocr.OcrBackend.AUTO -> R.string.backend_auto
    io.github.oxygenf2.repidocr_app.ocr.OcrBackend.CPU -> R.string.backend_cpu
    io.github.oxygenf2.repidocr_app.ocr.OcrBackend.XNNPACK -> R.string.backend_xnnpack
    io.github.oxygenf2.repidocr_app.ocr.OcrBackend.NNAPI -> R.string.backend_nnapi
}

/**
 * The Field Notes motif: a tilted paper fragment, citron crop corners and the
 * extracted-text strip — image becoming words. Pure Canvas, no assets.
 */
@Composable
private fun CaptureMotif(modifier: Modifier = Modifier) {
    val fc = fieldColors
    Box(modifier
        .fillMaxWidth()
        .height(176.dp)
        .clip(RoundedCornerShape(24.dp))
        .background(if (MaterialTheme.colorScheme.background.luminance() > 0.5f) Color(0xFF283023) else Color(0xFF303A28))
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            // Paper fragment.
            rotate(-10f, pivot = Offset(0.28f * w, 0.4f * h)) {
                drawRoundRect(
                    color = Color(0xFFF8F6E9),
                    topLeft = Offset(0.1f * w, 0.12f * h),
                    size = Size(0.44f * w, 0.72f * h),
                    cornerRadius = CornerRadius(6f, 6f),
                )
                drawCircle(Color(0xFF454A3A), radius = 0.02f * w, center = Offset(0.17f * w, 0.24f * h))
                drawLine(Color(0xFFC9CBBB), Offset(0.14f * w, 0.38f * h), Offset(0.46f * w, 0.38f * h), 3f)
                drawLine(Color(0xFFC9CBBB), Offset(0.14f * w, 0.5f * h), Offset(0.42f * w, 0.5f * h), 3f)
                drawLine(Color(0xFFC9CBBB), Offset(0.14f * w, 0.62f * h), Offset(0.48f * w, 0.62f * h), 3f)
            }
            // Crop corners (citron).
            val c = Citron
            val lw = 5f
            val m = Offset(0.14f * w, 0.1f * h)
            val cw = 0.08f * w
            drawLine(c, m, m + Offset(cw, 0f), lw)
            drawLine(c, m, m + Offset(0f, cw), lw)
            val m2 = Offset(0.88f * w, 0.9f * h)
            drawLine(c, m2, m2 - Offset(cw, 0f), lw)
            drawLine(c, m2, m2 - Offset(0f, cw), lw)
        }
        // Extracted strip.
        Surface(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 20.dp)
                .rotate(5f),
            color = fc.citron,
            contentColor = fc.onCitron,
            shape = RoundedCornerShape(4.dp),
        ) {
            Text(
                stringResource(R.string.home_extracted),
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                fontSize = 18.sp,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

@Composable
fun HistoryRow(entry: HistoryEntry, thumbnail: () -> Bitmap?, onOpen: (HistoryEntry) -> Unit) {
    Surface(
        onClick = { onOpen(entry) },
        color = Color.Transparent,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Snapshot thumbnail (or neutral placeholder).
            val bmp = thumbnail()
            val placeholder = Color(0xFFE9DFC9)
            if (bmp != null) {
                Image(
                    bmp.asImageBitmap(),
                    contentDescription = null,
                    modifier = Modifier
                        .size(width = 44.dp, height = 54.dp)
                        .clip(RoundedCornerShape(7.dp)),
                )
            } else {
                Box(
                    Modifier
                        .size(width = 44.dp, height = 54.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(placeholder),
                )
            }
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(
                    entry.fullText.replace(Regex("\\s+"), " ").trim().take(100).ifEmpty { entry.name },
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                        .format(Date(entry.createdAt)) + " · " + entry.fullText.length + " " +
                        stringResource(R.string.result_characters),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            FieldIcon("chevron", tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
