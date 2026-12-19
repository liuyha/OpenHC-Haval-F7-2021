package io.github.gcbond.openhc.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.github.gcbond.openhc.R
import io.github.gcbond.openhc.connection.ConnectionUiState
import io.github.gcbond.openhc.core.hisight.HiSightInput
import io.github.gcbond.openhc.platform.media.VideoDecoder
import io.github.gcbond.openhc.projection.ProjectionSurface
import kotlin.math.roundToInt

/**
 * 全屏投屏页：手机画面铺满屏幕（藏起状态栏和导航栏），触摸交给 [onInput]。
 * 返回键回首页、连接保持（由调用方处理），首页可以再点「回到投屏画面」。
 */
@Composable
internal fun ProjectionScreen(
    state: ConnectionUiState,
    decoder: VideoDecoder?,
    touchResets: Int,
    onInput: (HiSightInput) -> Unit,
    onHome: () -> Unit,
) {
    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        ProjectionSurface(
            decoder = decoder,
            videoWidth = state.videoWidth,
            videoHeight = state.videoHeight,
            onInput = onInput,
            modifier = Modifier.fillMaxSize(),
            fullScreen = io.github.gcbond.openhc.connection.DisplayArea.activeFullScreen,
            touchResetKey = touchResets,
        )
        if (!state.firstFrame) {
            Text(stringResource(R.string.projection_waiting_frame), color = Color.White, modifier = Modifier.align(Alignment.Center))
        }
        state.decoderProblem?.let {
            Text(
                stringResource(R.string.projection_decoder_problem, it),
                color = Color.White,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(12.dp)
                    .background(Color(0xAA000000))
                    .padding(8.dp),
            )
        }
        CarViewport { ProjectionHomeButton(onHome) }
    }
}

/** 仅按钮本身拦截触摸。可以拖开按钮，避免挡住手机端的导航或媒体控件。 */
@Composable
private fun ProjectionHomeButton(onHome: () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val inset = with(LocalDensity.current) { 40.dp.toPx() }
        var position by remember(constraints, inset) { mutableStateOf(Offset(inset, inset)) }
        var button by remember { mutableStateOf(IntSize.Zero) }
        val right = (constraints.maxWidth - button.width).coerceAtLeast(0).toFloat()
        val bottom = (constraints.maxHeight - button.height).coerceAtLeast(0).toFloat()
        val colors = Palette
        BackButton(
            stringResource(R.string.return_home), onHome,
            Modifier.offset { IntOffset(position.x.roundToInt(), position.y.roundToInt()) }
                .onSizeChanged { button = it }
                .pointerInput(right, bottom) {
                    detectDragGestures { change, amount ->
                        change.consume()
                        position = Offset(
                            (position.x + amount.x).coerceIn(0f, right),
                            (position.y + amount.y).coerceIn(0f, bottom),
                        )
                    }
                }
                .panel(colors, fill = colors.Raised),
            floating = true,
        )
    }
}
