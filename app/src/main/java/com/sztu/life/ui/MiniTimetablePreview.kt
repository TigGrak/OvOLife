package com.sztu.life.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import com.ovolife.app.R
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Small phone mock of the real timetable page, used by the theme preview card. */
@Composable
fun MiniTimetablePreview(
    background: Color,
    surface: Color,
    primary: Color,
    onSurface: Color,
    onSurfaceVariant: Color,
    outline: Color,
    showWeekends: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val dayCount = if (showWeekends) 7 else 5
        val dayLabels = stringArrayResource(R.array.weekday_short).take(dayCount)
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(background)
            .padding(start = 10.dp, end = 8.dp, top = 14.dp),
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.timetable_preview_weeks, 14), fontSize = 8.sp, lineHeight = 10.sp, fontWeight = FontWeight.SemiBold, color = onSurface)
                Text("12.7 - 12.13", fontSize = 5.sp, lineHeight = 7.sp, color = onSurfaceVariant)
            }
            Icon(
                imageVector = Icons.Rounded.Refresh,
                contentDescription = null,
                tint = onSurfaceVariant,
                modifier = Modifier.size(9.dp),
            )
        }
        Spacer(Modifier.height(3.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            Spacer(Modifier.width(12.dp))
            repeat(dayCount) { index ->
                Text(
                    text = dayLabels[index],
                    fontSize = 5.sp,
                    color = if (index == 2) primary else onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                )
            }
        }
        Spacer(Modifier.height(2.dp))
        BoxWithConstraints(modifier = Modifier.fillMaxWidth().weight(1f)) {
            val axisWidth = 12.dp
            val gridWidth = maxWidth - axisWidth
            val columnWidth = gridWidth / dayCount
            val rowHeight = maxHeight / 15

            // left time axis
            Column(modifier = Modifier.width(axisWidth).fillMaxHeight()) {
                val periodOrder = (1..10).toList() + 15 + (11..14).toList()
                repeat(15) { index ->
                    Box(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "${periodOrder[index]}",
                            fontSize = 5.sp,
                            lineHeight = 6.sp,
                            color = onSurfaceVariant,
                        )
                    }
                }
            }
            // grid
            Column(
                modifier = Modifier
                    .padding(start = axisWidth)
                    .fillMaxSize(),
            ) {
                repeat(15) {
                    Row(modifier = Modifier.fillMaxWidth().weight(1f)) {
                        repeat(dayCount) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .border(0.3.dp, outline.copy(alpha = 0.18f)),
                            )
                        }
                    }
                }
            }
            // today column
            Box(
                modifier = Modifier
                    .offset(x = axisWidth + columnWidth * 2)
                    .width(columnWidth)
                    .fillMaxHeight()
                    .background(primary.copy(alpha = 0.12f)),
            )
            // courses
            CoursePreviewBlock(
                color = primary,
                modifier = Modifier
                    .offset(x = axisWidth + 1.dp, y = 1.dp)
                    .width(columnWidth - 2.dp)
                    .height(rowHeight * 2 - 2.dp),
            )
            CoursePreviewBlock(
                color = colorForIndex(1),
                modifier = Modifier
                    .offset(x = axisWidth + columnWidth * 2 + 1.dp, y = rowHeight * 2 + 1.dp)
                    .width(columnWidth - 2.dp)
                    .height(rowHeight * 2 - 2.dp),
            )
            CoursePreviewBlock(
                color = colorForIndex(3),
                modifier = Modifier
                    .offset(x = axisWidth + columnWidth * 3 + 1.dp, y = rowHeight * 3 + 1.dp)
                    .width(columnWidth - 2.dp)
                    .height(rowHeight * 2 - 2.dp),
            )
            // current time line + capsule
            Box(
                modifier = Modifier
                    .offset(x = axisWidth + columnWidth * 2, y = rowHeight * 10)
                    .width(columnWidth)
                    .height(1.dp)
                    .background(primary),
            )
            Box(
                modifier = Modifier
                    .offset(x = 0.dp, y = rowHeight * 10 - 3.dp)
                    .width(axisWidth)
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(primary),
            )
        }
    }
}

@Composable
private fun CoursePreviewBlock(color: Color, modifier: Modifier) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(4.dp))
            .background(color.copy(alpha = 0.22f))
            .border(0.5.dp, color.copy(alpha = 0.65f), RoundedCornerShape(4.dp)),
    )
}

private fun colorForIndex(index: Int): Color = when (index % 4) {
    0 -> Color(0xFF3B82F6)
    1 -> Color(0xFF10B981)
    2 -> Color(0xFF8B5CF6)
    else -> Color(0xFFF59E0B)
}



