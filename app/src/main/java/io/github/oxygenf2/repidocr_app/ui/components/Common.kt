package io.github.oxygenf2.repidocr_app.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.oxygenf2.repidocr_app.R
import io.github.oxygenf2.repidocr_app.ui.theme.fieldColors

/** Shared Field Notes chrome: buttons, top bar, bottom nav, toast, sheet. */

enum class NavRoot(@StringRes val labelRes: Int, val icon: String) {
    SCAN(R.string.nav_scan, "scan"),
    BATCH(R.string.nav_batch, "batch"),
    HISTORY(R.string.nav_history, "history"),
}

@Composable
fun FieldIcon(name: String, modifier: Modifier = Modifier, tint: Color = MaterialTheme.colorScheme.onSurface) {
    Icon(
        imageVector = FieldIcons.get(name),
        contentDescription = null,
        modifier = modifier.size(22.dp),
        tint = tint,
    )
}

@Composable
fun FieldButton(
    @StringRes labelRes: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: String? = null,
    primary: Boolean = false,
    enabled: Boolean = true,
) {
    val fc = fieldColors
    val bg = if (!enabled) fc.soft else if (primary) fc.citron else Color.Transparent
    val fg = if (!enabled) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f) else if (primary) fc.onCitron else fc.blue
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = 52.dp),
        shape = RoundedCornerShape(14.dp),
        color = bg,
        contentColor = fg,
        border = if (primary || !enabled) null else androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            icon?.let { FieldIcon(it, modifier = Modifier.padding(end = 8.dp).size(19.dp), tint = fg) }
            Text(
                stringResource(labelRes),
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.SemiBold,
                color = fg,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        }
    }
}

@Composable
fun FieldTopBar(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    trailing: @Composable () -> Unit = {},
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, end = 8.dp, top = 4.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            Surface(onClick = onBack, color = Color.Transparent, shape = RoundedCornerShape(50)) {
                Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    FieldIcon("back", tint = contentColor)
                }
            }
        }
        Column(Modifier.weight(1f).padding(start = if (onBack != null) 2.dp else 12.dp)) {
            Text(
                title,
                color = contentColor,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Text(
                    subtitle,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 3.dp),
                )
            }
        }
        trailing()
    }
}

@Composable
fun FieldIconButton(name: String, contentDescriptionRes: Int, onClick: () -> Unit) {
    val description = stringResource(contentDescriptionRes)
    Surface(onClick = onClick, color = Color.Transparent, shape = RoundedCornerShape(50), modifier = Modifier.semantics { contentDescription = description }) {
        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            FieldIcon(name, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun FieldBottomNav(current: NavRoot, onSelect: (NavRoot) -> Unit) {
    val fc = fieldColors
    val navLine = MaterialTheme.colorScheme.outlineVariant
    val activeColor = if (MaterialTheme.colorScheme.background.luminance() < 0.5f) {
        fc.citron
    } else {
        fc.blue
    }
    Surface(
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .height(68.dp)
            .drawBehind {
                drawLine(
                    color = navLine,
                    start = androidx.compose.ui.geometry.Offset(0f, 0f),
                    end = androidx.compose.ui.geometry.Offset(size.width, 0f),
                    strokeWidth = 1.dp.toPx(),
                )
            },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NavRoot.entries.forEach { root ->
                val active = root == current
                Surface(
                    onClick = { onSelect(root) },
                    modifier = Modifier
                        .weight(1f)
                        .height(68.dp),
                    color = Color.Transparent,
                    contentColor = if (active) activeColor else MaterialTheme.colorScheme.onSurfaceVariant,
                    shape = RoundedCornerShape(0.dp),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        FieldIcon(root.icon, modifier = Modifier.size(22.dp), tint = if (active) activeColor else MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            stringResource(root.labelRes),
                            fontSize = 11.sp,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (active) activeColor else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 3.dp),
                        )
                    }
                }
            }
        }
    }
}

/** Editorial page headline (Field Notes signature element). */
@Composable
fun FieldHeadline(text: String, modifier: Modifier = Modifier, fontSize: Int = 36) {
    Text(
        text,
        modifier = modifier,
        fontSize = fontSize.sp,
        lineHeight = (fontSize * 1.13).sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = (-0.5).sp,
    )
}

/** Single bottom toast/snackbar feedback (per interaction contract). */
@Composable
fun FieldToast(message: String?, modifier: Modifier = Modifier) {
    if (message == null) return
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.onSurface,
        contentColor = MaterialTheme.colorScheme.background,
        shadowElevation = 6.dp,
    ) {
        Text(message, modifier = Modifier.padding(14.dp), fontSize = 12.sp, lineHeight = 18.sp)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FieldSheet(
    onDismiss: () -> Unit,
    title: String,
    content: @Composable () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = 22.dp).padding(bottom = 28.dp)) {
            Text(title, fontSize = 25.sp, fontWeight = FontWeight.Medium, letterSpacing = (-0.3).sp)
            content()
        }
    }
}
