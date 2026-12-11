package com.example.smartlearningplatform.ui.screens

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

@Composable
internal fun ScrollablePage(
    modifier: Modifier,
    verticalArrangement: Arrangement.Vertical,
    content: @Composable ColumnScope.() -> Unit
) {
    val scroll = rememberScrollState()
    Box(modifier) {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(scroll)
                .padding(start = 16.dp, top = 16.dp, end = 30.dp, bottom = 16.dp),
            verticalArrangement = verticalArrangement,
            content = content
        )
        PageScrollbar(scroll, Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(28.dp))
    }
}

@Composable
private fun PageScrollbar(scroll: ScrollState, modifier: Modifier) {
    val maxScroll = scroll.maxValue
    if (maxScroll == 0 || maxScroll == Int.MAX_VALUE) return

    BoxWithConstraints(modifier.padding(vertical = 8.dp)) {
        val density = LocalDensity.current
        val trackPixels = with(density) { maxHeight.toPx() }
        if (trackPixels <= 0f || scroll.viewportSize <= 0) return@BoxWithConstraints

        val minimum = with(density) { 48.dp.toPx() }.coerceAtMost(trackPixels)
        val thumbPixels = (trackPixels * scroll.viewportSize / (scroll.viewportSize.toFloat() + maxScroll))
            .coerceIn(minimum, trackPixels)
        val travel = trackPixels - thumbPixels
        if (travel <= 0f) return@BoxWithConstraints

        val shape = RoundedCornerShape(8.dp)
        Box(
            Modifier.align(Alignment.Center).fillMaxHeight().width(6.dp)
                .background(MaterialTheme.colorScheme.surfaceVariant, shape)
        )
        Box(
            Modifier.align(Alignment.TopCenter)
                .offset { IntOffset(0, (travel * scroll.value / maxScroll).roundToInt()) }
                .width(28.dp)
                .height(with(density) { thumbPixels.toDp() })
                .draggable(
                    state = rememberDraggableState { delta -> scroll.dispatchRawDelta(delta * maxScroll / travel) },
                    orientation = Orientation.Vertical
                ),
            contentAlignment = Alignment.Center
        ) {
            Box(Modifier.fillMaxHeight().width(8.dp).background(MaterialTheme.colorScheme.primary, shape))
        }
    }
}
