package com.sztu.life.ui

import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.ovolife.app.ui.LocalUiMode
import com.ovolife.app.ui.UiMode
import top.yukonga.miuix.kmp.basic.IconButton as MiuixIconButton
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * Icon button with the same colour treatment as the KernelSU UI Kit:
 * Miuix uses an onBackground tint, optionally in a glass toolbar. Material uses a tonal
 * container with onSurfaceVariant content.
 */
@Composable
fun KitTopBarIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    glass: Boolean = false,
    roundFeedback: Boolean = false,
) {
    val toolbarModifier = if (roundFeedback) {
        modifier.clip(CircleShape).semantics { role = Role.Button }
    } else {
        modifier
    }
    when (LocalUiMode.current) {
        UiMode.Miuix -> {
            val iconContent: @Composable () -> Unit = {
                top.yukonga.miuix.kmp.basic.Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = MiuixTheme.colorScheme.onBackground,
                    modifier = Modifier.size(24.dp),
                )
            }
            if (glass && enabled) {
                if (roundFeedback) {
                    // Clip press feedback before the glass layer, and don't paint an
                    // additional blurred shadow beyond the circular action.
                    GlassIconButton(onClick = onClick, modifier = toolbarModifier, shadow = null, content = iconContent)
                } else {
                    GlassIconButton(onClick = onClick, modifier = toolbarModifier, content = iconContent)
                }
            } else {
                MiuixIconButton(onClick = onClick, modifier = toolbarModifier, enabled = enabled, content = iconContent)
            }
        }

        UiMode.Material -> androidx.compose.material3.IconButton(
            onClick = onClick,
            modifier = toolbarModifier,
            enabled = enabled,
            colors = IconButtonDefaults.iconButtonColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            ),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
            )
        }
    }
}


