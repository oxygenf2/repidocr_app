package io.github.oxygenf2.repidocr_app.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.oxygenf2.repidocr_app.R
import io.github.oxygenf2.repidocr_app.ocr.ActiveJob
import io.github.oxygenf2.repidocr_app.ocr.JobStatus
import io.github.oxygenf2.repidocr_app.ocr.OcrStage
import io.github.oxygenf2.repidocr_app.ui.AppViewModel
import io.github.oxygenf2.repidocr_app.ui.components.FieldButton
import io.github.oxygenf2.repidocr_app.ui.components.FieldHeadline
import io.github.oxygenf2.repidocr_app.ui.components.FieldIcon
import io.github.oxygenf2.repidocr_app.ui.components.FieldTopBar
import io.github.oxygenf2.repidocr_app.ui.theme.fieldColors

/**
 * Recognition in progress: three readable stages, indeterminate progress when
 * the runtime cannot report real progress, cancel with pending-acknowledgment
 * state, and first-class empty/failed/canceled outcomes (interaction spec 5).
 */
@Composable
fun RecognizingScreen(
    vm: AppViewModel,
    onResult: () -> Unit,
    onBack: () -> Unit,
    onExitToHome: () -> Unit,
) {
    val job by vm.singleJob.collectAsStateWithLifecycle()
    val current = job

    // Success navigates to the result exactly once.
    LaunchedEffect(current?.status, current?.resultId) {
        if (current?.status == JobStatus.DONE && current.resultId != null) {
            vm.openJobResult(current.resultId!!)
            onResult()
        }
    }

    if (current == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }

    val active = current.isActive
    val canceled = current.status == JobStatus.CANCELED
    val empty = current.status == JobStatus.EMPTY
    val failed = current.status == JobStatus.FAILED
    var confirmCancel by remember { mutableStateOf(false) }
    fun back() {
        if (active || current.status == JobStatus.WAITING) confirmCancel = true else onBack()
    }
    BackHandler { back() }

    Column(Modifier.fillMaxSize()) {
        FieldTopBar(
            title = stringResource(R.string.nav_scan),
            onBack = { back() },
        )

        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
        ) {
            val (headlineRes, infoRes) = when {
                canceled -> R.string.recognizing_canceled_title to R.string.recognizing_source_retained
                empty -> R.string.outcome_empty_title to R.string.outcome_empty_info
                failed -> R.string.outcome_failed_title to R.string.outcome_failed_info
                current.status == JobStatus.CANCEL_REQUESTED -> R.string.recognizing_headline to R.string.recognizing_stopping
                else -> R.string.recognizing_headline to R.string.recognizing_source_retained
            }
            FieldHeadline(stringResource(headlineRes), fontSize = 33)
            Text(
                stringResource(infoRes),
                modifier = Modifier.padding(top = 8.dp),
                fontSize = 12.sp,
                lineHeight = 18.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(Modifier.height(14.dp))

            if (active || current.status == JobStatus.CANCEL_REQUESTED) {
                val stageIndex = when (current.status) {
                    JobStatus.PREPARING -> 0
                    JobStatus.DETECTING -> 1
                    JobStatus.READING -> 2
                    else -> 2
                }
                val stages = listOf(
                    R.string.stage_preparing,
                    R.string.stage_detecting,
                    R.string.stage_reading,
                )
                stages.forEachIndexed { i, res ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = if (i == stageIndex) fieldColors.citron else MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = if (i == stageIndex) fieldColors.onCitron else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(28.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                if (i < stageIndex) {
                                    FieldIcon("check", modifier = Modifier.size(14.dp))
                                } else {
                                    Text("${i + 1}", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                        Text(
                            stringResource(res),
                            modifier = Modifier.padding(start = 12.dp).weight(1f),
                            fontSize = 13.sp,
                            fontWeight = if (i == stageIndex) FontWeight.SemiBold else FontWeight.Normal,
                        )
                        if (i == stageIndex && current.status != JobStatus.CANCEL_REQUESTED) {
                            Text(stringResource(R.string.stage_running), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp),
                    color = MaterialTheme.colorScheme.secondary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                )
                if (current.status == JobStatus.CANCEL_REQUESTED) {
                    Text(
                        stringResource(R.string.recognizing_stopping),
                        modifier = Modifier.padding(top = 10.dp),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // Bottom action per state.
        Box(Modifier.padding(20.dp)) {
            when {
                current.status == JobStatus.CANCEL_REQUESTED -> FieldButton(
                    R.string.recognizing_stopping,
                    {},
                    enabled = false,
                    modifier = Modifier.fillMaxWidth(),
                )
                active -> FieldButton(
                    R.string.action_cancel,
                    { vm.cancelSingle() },
                    modifier = Modifier.fillMaxWidth(),
                )
                else -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FieldButton(
                        R.string.outcome_review_again,
                        { onBack() },
                        modifier = Modifier.weight(1f),
                    )
                    FieldButton(
                        R.string.action_retry,
                        { vm.retrySingle() },
                        primary = true,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
    if (confirmCancel) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { confirmCancel = false },
            title = { Text(stringResource(R.string.recognizing_cancel_title)) },
            text = { Text(stringResource(R.string.recognizing_cancel_info)) },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    confirmCancel = false
                    vm.cancelSingle()
                }) { Text(stringResource(R.string.action_confirm)) }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { confirmCancel = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}
