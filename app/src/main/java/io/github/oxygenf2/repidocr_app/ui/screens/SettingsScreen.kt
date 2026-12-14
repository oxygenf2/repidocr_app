package io.github.oxygenf2.repidocr_app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.oxygenf2.repidocr_app.R
import io.github.oxygenf2.repidocr_app.data.AppLanguage
import io.github.oxygenf2.repidocr_app.data.ThemeMode
import io.github.oxygenf2.repidocr_app.ocr.OcrBackend
import io.github.oxygenf2.repidocr_app.ocr.OcrStage
import io.github.oxygenf2.repidocr_app.ui.AppViewModel
import io.github.oxygenf2.repidocr_app.ui.EngineState
import io.github.oxygenf2.repidocr_app.ui.components.FieldButton
import io.github.oxygenf2.repidocr_app.ui.components.FieldHeadline
import io.github.oxygenf2.repidocr_app.ui.components.FieldIcon
import io.github.oxygenf2.repidocr_app.ui.components.FieldSheet
import io.github.oxygenf2.repidocr_app.ui.components.FieldTopBar
import io.github.oxygenf2.repidocr_app.ui.theme.fieldColors

/**
 * Settings: theme + language (live), history policy (immediate), and the
 * per-stage inference offload selection which applies on Apply and re-probes
 * the engine (spec 9). Acceleration only appears as working options once
 * probing succeeds; failures fall back per AUTO rules.
 */
@Composable
fun SettingsScreen(vm: AppViewModel, onClose: () -> Unit) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val engineState by vm.engineState.collectAsStateWithLifecycle()
    val fc = fieldColors

    var detBackend by remember(settings.detBackend) { mutableStateOf(settings.detBackend) }
    var recBackend by remember(settings.recBackend) { mutableStateOf(settings.recBackend) }
    var showAbout by remember { mutableStateOf(false) }
    var showClearHistory by remember { mutableStateOf(false) }
    var showLicense by rememberSaveable { mutableStateOf(false) }
    val scrollState = rememberScrollState()

    if (showLicense) {
        LicenseScreen(onClose = { showLicense = false })
        return
    }

    Column(Modifier.fillMaxSize()) {
        FieldTopBar(title = stringResource(R.string.settings_title), onBack = onClose)
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
        ) {
            FieldHeadline(stringResource(R.string.settings_appearance), fontSize = 30)

            SectionLabel(stringResource(R.string.settings_theme))
            ChipRow(
                options = listOf(
                    ThemeMode.SYSTEM to R.string.theme_system,
                    ThemeMode.LIGHT to R.string.theme_light,
                    ThemeMode.DARK to R.string.theme_dark,
                ),
                selected = settings.theme,
                onSelect = { vm.setTheme(it) },
            )

            SectionLabel(stringResource(R.string.settings_language))
            ChipRow(
                options = listOf(
                    AppLanguage.DEVICE to R.string.language_device,
                    AppLanguage.DE to R.string.language_de,
                    AppLanguage.EN to R.string.language_en,
                    AppLanguage.FR to R.string.language_fr,
                    AppLanguage.JA to R.string.language_ja,
                    AppLanguage.ZH to R.string.language_zh,
                    AppLanguage.ZH_HANT to R.string.language_zh_hant,
                ),
                selected = settings.language,
                onSelect = { vm.setLanguage(it) },
            )

            Spacer(Modifier.height(18.dp))
            FieldHeadline(stringResource(R.string.settings_engine), fontSize = 30)

            SectionLabel(stringResource(R.string.settings_backend))
            BackendChips(detBackend, recBackend, onDet = { detBackend = it }, onRec = { recBackend = it })
            Text(
                stringResource(R.string.settings_backend_info),
                fontSize = 11.sp,
                lineHeight = 16.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )

            val statusText = when (val state = engineState) {
                is EngineState.Ready -> stringResource(
                    R.string.settings_backend_effective,
                    stringResource(backendLabel(state.backends.det)),
                    stringResource(backendLabel(state.backends.rec)),
                )
                EngineState.Loading -> stringResource(R.string.settings_backend_probing)
                is EngineState.Error ->
                    if (state.missingModels) stringResource(R.string.settings_missing_models)
                    else stringResource(R.string.settings_backend_probe_failed, state.detail ?: "")
            }
            Text(
                statusText,
                fontSize = 11.sp,
                lineHeight = 16.sp,
                color = if (engineState is EngineState.Error) MaterialTheme.colorScheme.error else fc.blue,
                modifier = Modifier.padding(top = 6.dp),
            )

            val dirty = detBackend != settings.detBackend || recBackend != settings.recBackend
            FieldButton(
                R.string.settings_apply,
                { vm.applyBackends(detBackend, recBackend) },
                primary = dirty,
                enabled = dirty,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
            )

            Text(
                stringResource(R.string.settings_engine_info),
                fontSize = 11.sp,
                lineHeight = 16.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 10.dp),
            )

            Spacer(Modifier.height(18.dp))
            FieldHeadline(stringResource(R.string.settings_data), fontSize = 30)

            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.settings_save_history), fontSize = 13.sp)
                    Text(
                        stringResource(R.string.settings_save_history_info),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                Switch(
                    checked = settings.saveHistory,
                    onCheckedChange = { vm.setSaveHistory(it) },
                    colors = SwitchDefaults.colors(
                        checkedTrackColor = fc.citron,
                        checkedThumbColor = fc.onCitron,
                    ),
                )
            }

            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(R.string.history_clear),
                    modifier = Modifier.weight(1f),
                    fontSize = 13.sp,
                )
                androidx.compose.material3.TextButton(onClick = { showClearHistory = true }) {
                    Text(stringResource(R.string.history_clear), color = MaterialTheme.colorScheme.error)
                }
            }

            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp)
                    .clickable { showAbout = true },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.settings_about), fontSize = 13.sp)
                    Text(
                        stringResource(R.string.settings_about_info),
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                FieldIcon("chevron", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            FieldButton(
                R.string.license_title,
                { showLicense = true },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    if (showAbout) {
        FieldSheet(onDismiss = { showAbout = false }, title = stringResource(R.string.settings_about)) {
            Text(
                stringResource(R.string.settings_about_info),
                fontSize = 12.sp,
                lineHeight = 18.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 10.dp),
            )
        }
    }
    if (showClearHistory) {
        FieldSheet(onDismiss = { showClearHistory = false }, title = stringResource(R.string.history_clear_title)) {
            Text(
                stringResource(R.string.history_clear_info),
                fontSize = 12.sp,
                lineHeight = 18.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 12.dp),
            )
            FieldButton(R.string.action_confirm, {
                showClearHistory = false
                vm.clearAllHistory()
            }, primary = true, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        modifier = Modifier.padding(top = 18.dp, bottom = 8.dp),
        fontSize = 11.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun <T> ChipRow(options: List<Pair<T, Int>>, selected: T, onSelect: (T) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (value, labelRes) ->
            val active = value == selected
            Surface(
                onClick = { onSelect(value) },
                modifier = Modifier.heightIn(min = 48.dp).semantics { this.selected = active },
                color = if (active) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.surfaceVariant,
                contentColor = if (active) MaterialTheme.colorScheme.background else MaterialTheme.colorScheme.onSurfaceVariant,
                shape = RoundedCornerShape(20.dp),
            ) {
                androidx.compose.foundation.layout.Box(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
                    Text(stringResource(labelRes), fontSize = 12.sp, lineHeight = 18.sp)
                }
            }
        }
    }
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun BackendChips(det: OcrBackend, rec: OcrBackend, onDet: (OcrBackend) -> Unit, onRec: (OcrBackend) -> Unit) {
    val options = listOf(
        OcrBackend.AUTO to R.string.backend_auto,
        OcrBackend.CPU to R.string.backend_cpu,
        OcrBackend.XNNPACK to R.string.backend_xnnpack,
        OcrBackend.NNAPI to R.string.backend_nnapi_short,
    )
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        listOf(Triple(R.string.backend_detection, det, onDet), Triple(R.string.backend_recognition, rec, onRec)).forEach { (label, current, onSelect) ->
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(label), fontSize = 12.sp, lineHeight = 18.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    options.forEach { (value, labelRes) ->
                        BackendChip(stringResource(labelRes), current == value) { onSelect(value) }
                    }
                }
            }
        }
    }
}

@Composable
private fun BackendChip(label: String, active: Boolean, onClick: () -> Unit) {
    val fc = fieldColors
    Surface(
        onClick = onClick,
        modifier = Modifier.heightIn(min = 48.dp).semantics { selected = active },
        color = if (active) fc.citron else MaterialTheme.colorScheme.surfaceVariant,
        contentColor = if (active) fc.onCitron else MaterialTheme.colorScheme.onSurfaceVariant,
        shape = RoundedCornerShape(20.dp),
    ) {
        androidx.compose.foundation.layout.Box(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
            Text(label, fontSize = 12.sp, lineHeight = 18.sp)
        }
    }
}

@Composable
private fun backendLabel(backend: OcrBackend): Int = when (backend) {
    OcrBackend.AUTO -> R.string.backend_auto
    OcrBackend.CPU -> R.string.backend_cpu
    OcrBackend.XNNPACK -> R.string.backend_xnnpack
    OcrBackend.NNAPI -> R.string.backend_nnapi
}
