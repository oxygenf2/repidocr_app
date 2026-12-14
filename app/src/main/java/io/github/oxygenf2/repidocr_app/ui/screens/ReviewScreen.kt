package io.github.oxygenf2.repidocr_app.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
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
 * Image review: orientation + crop check before recognition (spec section 4.3).
 * Transforms are applied eagerly by the VM; the original is never mutated.
 */
@Composable
fun ReviewScreen(vm: AppViewModel, onRecognized: () -> Unit, onBack: () -> Unit) {
    val review by vm.review.collectAsStateWithLifecycle()
    val state = review ?: run {
        // No pending source (e.g. process death): leave gracefully.
        androidx.compose.runtime.LaunchedEffect(Unit) { onBack() }
        return
    }

    Column(Modifier.fillMaxSize()) {
        FieldTopBar(title = stringResource(R.string.review_title), onBack = onBack)
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
        ) {
            FieldHeadline(stringResource(R.string.review_title), fontSize = 30)
            Text(
                stringResource(R.string.review_info),
                modifier = Modifier.padding(top = 8.dp),
                fontSize = 12.sp,
                lineHeight = 18.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 16.dp),
                shape = RoundedCornerShape(19.dp),
                color = fieldColors.viewer,
            ) {
                val imageBitmap = androidx.compose.runtime.remember(state.display) {
                    AppViewModel.bitmapFrom(state.display).asImageBitmap()
                }
                Image(
                    bitmap = imageBitmap,
                    contentDescription = state.display.name,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(19.dp)),
                    contentScale = ContentScale.FillWidth,
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FieldButton(
                    R.string.review_rotate,
                    { vm.rotateReview() },
                    icon = "rotate",
                    modifier = Modifier.weight(1f),
                )
                FieldButton(
                    if (state.cropped) R.string.review_crop_full else R.string.review_crop_center,
                    { vm.toggleReviewCrop() },
                    modifier = Modifier.weight(1f),
                )
            }

            Text(
                state.display.name,
                modifier = Modifier.padding(top = 12.dp),
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                androidx.compose.material3.TextButton(onClick = {
                    vm.resetReview()
                    onBack()
                }) { Text(stringResource(R.string.review_retake), color = MaterialTheme.colorScheme.secondary) }
                androidx.compose.material3.TextButton(onClick = {
                    // Replace: home gallery flow; clearing review returns to caller.
                    vm.resetReview()
                    onBack()
                }) { Text(stringResource(R.string.review_replace), color = MaterialTheme.colorScheme.secondary) }
            }
        }

        Box(Modifier.padding(20.dp)) {
            FieldButton(
                R.string.review_recognize,
                {
                    if (vm.recognize()) onRecognized()
                },
                icon = "scan",
                primary = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
