package io.github.oxygenf2.repidocr_app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.oxygenf2.repidocr_app.R
import io.github.oxygenf2.repidocr_app.ui.AppViewModel
import io.github.oxygenf2.repidocr_app.ui.components.FieldButton
import io.github.oxygenf2.repidocr_app.ui.components.FieldHeadline
import io.github.oxygenf2.repidocr_app.ui.components.FieldTopBar
import io.github.oxygenf2.repidocr_app.ui.theme.fieldColors

/**
 * Full-text correction editor. Seeded from the current full text (correction
 * if present, otherwise joined original blocks). A dirty draft is protected
 * by an explicit keep/discard sheet (spec 6.2); original blocks stay immutable.
 */
@Composable
fun EditScreen(vm: AppViewModel, onClose: () -> Unit) {
    val opened by vm.opened.collectAsStateWithLifecycle()
    val data = opened ?: run {
        LaunchedEffect(Unit) { onClose() }
        return
    }

    var draft by rememberSaveable(data.result.id, stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue(data.result.fullText)) }
    val initial = rememberSaveable(data.result.id) { data.result.fullText }
    val dirty = draft.text != initial
    var confirmExit by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose { }
    }

    fun close() {
        if (dirty) confirmExit = true else onClose()
    }
    BackHandler { close() }

    Column(Modifier.fillMaxSize()) {
        FieldTopBar(title = stringResource(R.string.result_edit_text), onBack = { close() })
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
        ) {
            FieldHeadline(stringResource(R.string.edit_title), fontSize = 30)
            Text(
                stringResource(R.string.result_original_note),
                fontSize = 11.sp,
                lineHeight = 17.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp),
            )
            androidx.compose.material3.OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 14.dp)
                    .weight(1f),
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 14.sp,
                    lineHeight = 22.sp,
                ),
                shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
            )
            Text(
                stringResource(R.string.edit_empty_note),
                fontSize = 11.sp,
                lineHeight = 17.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 10.dp),
            )
        }
        Box(Modifier.padding(20.dp)) {
            FieldButton(
                R.string.edit_save,
                {
                    vm.saveCorrection(draft.text)
                    onClose()
                },
                primary = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    if (confirmExit) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { confirmExit = false },
            title = { Text(stringResource(R.string.edit_dirty_title)) },
            text = { Text(stringResource(R.string.edit_dirty_info)) },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = { confirmExit = false }) {
                    Text(stringResource(R.string.action_keep_editing), color = MaterialTheme.colorScheme.secondary)
                }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = {
                    confirmExit = false
                    onClose()
                }) {
                    Text(stringResource(R.string.action_discard), color = MaterialTheme.colorScheme.error)
                }
            },
        )
    }
}
