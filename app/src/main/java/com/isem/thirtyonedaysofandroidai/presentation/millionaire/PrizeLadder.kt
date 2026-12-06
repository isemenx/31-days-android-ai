package com.isem.thirtyonedaysofandroidai.presentation.millionaire

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import com.isem.thirtyonedaysofandroidai.domain.QUESTIONS_PER_GAME

/**
 * A slim 10-step ladder: steps [climbed] in gold, step [current] highlighted (or in
 * [currentColor]), the rest still ahead. [description] is what TalkBack reads instead.
 */
@Composable
internal fun PrizeLadder(
    climbed: Int,
    current: Int?,
    description: String,
    modifier: Modifier = Modifier,
    currentColor: Color = MillionaireTheme.colors.ladderCurrent,
) {
    val colors = MillionaireTheme.colors
    Row(
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        modifier = modifier
            .fillMaxWidth()
            .clearAndSetSemantics { contentDescription = description },
    ) {
        repeat(QUESTIONS_PER_GAME) { step ->
            val color = when {
                step < climbed -> colors.prize
                step == current -> currentColor
                else -> colors.ladderAhead
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(7.dp)
                    .background(color, RoundedCornerShape(3.dp)),
            )
        }
    }
}
