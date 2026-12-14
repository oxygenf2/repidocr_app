package io.github.oxygenf2.repidocr_app.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.oxygenf2.repidocr_app.R
import io.github.oxygenf2.repidocr_app.ocr.BatchItem
import io.github.oxygenf2.repidocr_app.ocr.JobStatus
import io.github.oxygenf2.repidocr_app.ocr.QueueMode
import io.github.oxygenf2.repidocr_app.ui.AppViewModel
import io.github.oxygenf2.repidocr_app.ui.components.FieldBottomNav
import io.github.oxygenf2.repidocr_app.ui.components.FieldButton
import io.github.oxygenf2.repidocr_app.ui.components.FieldHeadline
import io.github.oxygenf2.repidocr_app.ui.components.FieldIcon
import io.github.oxygenf2.repidocr_app.ui.components.FieldIconButton
import io.github.oxygenf2.repidocr_app.ui.components.NavRoot
import io.github.oxygenf2.repidocr_app.ui.theme.fieldColors

/**
 * Batch tab: big processed/total fraction, thin determinate progress, derived
 * summary counts and per-item actions. Start dispatches one item at a time;
 * pause drains the current item (spec 7).
 */
@Composable
fun BatchScreen(vm: AppViewModel, onOpenResult: (String) -> Unit, onNavigateRoot: (NavRoot) -> Unit) {
    val queue by vm.queue.collectAsStateWithLifecycle()
    val mode by vm.queueMode.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(maxItems = 8)) { uris ->
        if (uris.isNotEmpty()) vm.onPicked(uris, forBatch = true)
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.nav_batch),
                modifier = Modifier.weight(1f).padding(start = 12.dp),
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }

        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
        ) {
            FieldHeadline(stringResource(R.string.batch_headline))
            Spacer(Modifier.height(6.dp))

            val done = queue.count { it.status.isTerminalDone() }
            Text(
                "${done} / ${queue.size}",
                fontSize = 56.sp,
                lineHeight = 64.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = (-2).sp,
                modifier = Modifier.padding(top = 12.dp),
            )
            val modeLabel = when (mode) {
                QueueMode.IDLE -> R.string.batch_idle
                QueueMode.RUNNING -> R.string.batch_running
                QueueMode.PAUSE_REQUESTED -> R.string.batch_pause_requested
                QueueMode.PAUSED -> R.string.batch_paused
                QueueMode.FINISHED -> R.string.batch_finished
            }
            Text(
                stringResource(R.string.batch_processed) + " · " + stringResource(modeLabel),
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
            LinearProgressIndicator(
                progress = { if (queue.isEmpty()) 0f else done.toFloat() / queue.size },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 14.dp),
                color = MaterialTheme.colorScheme.secondary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
            )

            // Derived counts from actual item states.
            val doneCount = queue.count { it.status == JobStatus.DONE }
            val failedCount = queue.count { it.status == JobStatus.FAILED }
            val emptyCount = queue.count { it.status == JobStatus.EMPTY }
            val waitingCount = queue.count { it.status == JobStatus.WAITING }
            Text(
                "$doneCount ${stringResource(R.string.batch_done)} · " +
                    "$failedCount ${stringResource(R.string.batch_failed)} · " +
                    "$emptyCount ${stringResource(R.string.batch_no_text)} · " +
                    "$waitingCount ${stringResource(R.string.batch_waiting)}",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(Modifier.height(8.dp))

            if (queue.isEmpty()) {
                Text(
                    stringResource(R.string.batch_empty),
                    modifier = Modifier.padding(vertical = 24.dp),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                queue.forEach { item -> QueueRow(item, onOpenResult, vm) }
            }
        }

        // Bottom actions: add + start/pause/resume.
        Row(
            Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            FieldButton(
                R.string.batch_add,
                { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                icon = "plus",
                modifier = Modifier.weight(1f),
            )
            when (mode) {
                QueueMode.RUNNING, QueueMode.PAUSE_REQUESTED -> FieldButton(
                    R.string.batch_pause,
                    { vm.pauseQueue() },
                    primary = true,
                    enabled = mode == QueueMode.RUNNING,
                    modifier = Modifier.weight(1f),
                )
                else -> {
                    val hasWaiting = queue.any { it.status == JobStatus.WAITING }
                    FieldButton(
                        if (mode == QueueMode.PAUSED) R.string.batch_resume else R.string.batch_start,
                        {
                            if (mode == QueueMode.PAUSED) vm.resumeQueue()
                            else vm.startQueue(settings.saveHistory)
                        },
                        primary = true,
                        enabled = hasWaiting,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        FieldBottomNav(current = NavRoot.BATCH, onSelect = onNavigateRoot)
    }
}

private fun JobStatus.isTerminalDone(): Boolean =
    this in setOf(JobStatus.DONE, JobStatus.EMPTY, JobStatus.FAILED, JobStatus.CANCELED)

@Composable
private fun QueueRow(item: BatchItem, onOpenResult: (String) -> Unit, vm: AppViewModel) {
    val fc = fieldColors
    val running = item.status in setOf(
        JobStatus.PREPARING, JobStatus.DETECTING, JobStatus.READING, JobStatus.CANCEL_REQUESTED,
    )
    Surface(
        color = if (running) MaterialTheme.colorScheme.secondaryContainer else androidx.compose.ui.graphics.Color.Transparent,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp, horizontal = if (running) 10.dp else 0.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(width = 40.dp, height = 50.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(fc.soft),
            )
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(item.name, fontSize = 13.sp, maxLines = 1)
                Text(
                    statusLabel(item.status),
                    fontSize = 11.sp,
                    color = when (item.status) {
                        JobStatus.FAILED -> MaterialTheme.colorScheme.error
                        JobStatus.DONE -> MaterialTheme.colorScheme.onSurfaceVariant
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            when (item.status) {
                JobStatus.DONE -> item.resultId?.let {
                    FieldIconButton("chevron", R.string.action_open) { onOpenResult(it) }
                }
                JobStatus.FAILED, JobStatus.EMPTY, JobStatus.CANCELED -> androidx.compose.material3.TextButton(
                    onClick = { vm.retryItem(item.jobId) },
                ) { Text(stringResource(R.string.action_retry), fontSize = 12.sp, color = MaterialTheme.colorScheme.secondary) }
                JobStatus.WAITING -> FieldIconButton("close", R.string.batch_remove) { vm.removeWaiting(item.jobId) }
                else -> {}
            }
        }
    }
}

@Composable
private fun statusLabel(status: JobStatus): String = stringResource(
    when (status) {
        JobStatus.WAITING -> R.string.batch_waiting
        JobStatus.PREPARING, JobStatus.DETECTING, JobStatus.READING -> R.string.batch_running
        JobStatus.CANCEL_REQUESTED -> R.string.batch_pause_requested
        JobStatus.DONE -> R.string.batch_done
        JobStatus.EMPTY -> R.string.batch_no_text
        JobStatus.FAILED -> R.string.batch_failed
        JobStatus.CANCELED -> R.string.batch_canceled
    },
)
