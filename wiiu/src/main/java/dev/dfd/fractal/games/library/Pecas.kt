/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 *
 * Copyright (c) 2026 DFD
 * Forja: the pieces of the library screens that the game settings use */

package dev.dfd.fractal.games.library

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import dev.dfd.fractal.common.ui.fractal.DialogButtonLegend
import dev.dfd.fractal.common.ui.fractal.FractalButton
import dev.dfd.fractal.common.ui.fractal.dialogHints
import dev.dfd.fractal.common.ui.fractal.focusOnOpen
import dev.dfd.fractal.common.ui.icons.FractalIcons
import dev.dfd.fractal.common.ui.localization.tr
import dev.dfd.fractal.common.ui.theme.FractalTheme
import dev.dfd.fractal.common.ui.theme.fractalSurface
import dev.dfd.fractal.nativeinterface.NativeGameTitles.Game

/** The game's title art, or the Fractal mark when the title has no icon. */
@Composable
fun GameArt(game: Game, modifier: Modifier = Modifier, blurred: Boolean = false, blurRadius: Dp = 18.dp) {
    val icon = game.icon
    Box(modifier.background(FractalTheme.colors.surfaceHigh), contentAlignment = Alignment.Center) {
        if (icon != null) {
            Image(
                icon,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().then(if (blurred && blurRadius > 0.dp) Modifier.blur(blurRadius) else Modifier),
            )
        } else if (!blurred) {
            Icon(FractalIcons.Gamepad, contentDescription = null, tint = FractalTheme.colors.textSecondary.copy(alpha = 0.5f), modifier = Modifier.fillMaxSize(0.45f))
        }
    }
}

/** Menu as a centered panel: works with touch and gamepad (focus starts on the first action). */
@Composable
fun ActionSheet(title: String, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .padding(vertical = 12.dp)
                .widthIn(min = 300.dp, max = 460.dp)
                .fractalSurface(FractalTheme.shapes.panel, FractalTheme.surface, MaterialTheme.colorScheme.surfaceContainer)
                .padding(18.dp),
        ) {
            Text(
                title,
                style = MaterialTheme.typography.titleLarge,
                color = FractalTheme.colors.text,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(10.dp))
            HorizontalDivider(color = FractalTheme.colors.border.copy(alpha = 0.55f))
            Spacer(Modifier.height(10.dp))
            Column(
                Modifier.weight(1f, fill = false).focusOnOpen().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                content()
            }
            // pinned under the actions, so it stays in view while they scroll
            DialogButtonLegend(dialogHints(confirm = tr("Select"), cancel = tr("Close")))
        }
    }
}

@Composable
fun SheetAction(text: String, icon: ImageVector, onClick: () -> Unit) {
    FractalButton(text, onClick, icon = icon, modifier = Modifier.fillMaxWidth(), maxLines = 2)
}

