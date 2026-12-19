package io.github.gcbond.openhc.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import io.github.gcbond.openhc.R

@Composable
internal fun ActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    enabled: Boolean = true,
    icon: Int? = null,
    large: Boolean = false,
    plain: Boolean = false,
) {
    val colors = Palette
    val foreground = when {
        primary -> Color.White
        plain -> colors.Text2
        else -> colors.Text
    }
    val shape = RoundedCornerShape(50)
    Row(
        modifier.alpha(if (enabled) 1f else .48f)
            .then(if (primary) Modifier.shadow(10.dp, shape, spotColor = colors.On, ambientColor = colors.On) else Modifier)
            .clip(shape)
            .background(if (primary) colors.On else if (plain) Color.Transparent else colors.Track)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .heightIn(min = if (large) 73.dp else 60.dp)
            .padding(horizontal = if (plain) 7.dp else if (large) 34.dp else 26.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
    ) {
        if (icon != null) CarIcon(icon, foreground, Modifier.size(if (large) 32.dp else 29.dp))
        Text(text, style = carText(if (large && !plain) 23 else 21, if (plain) FontWeight.Medium else FontWeight.SemiBold), color = foreground)
    }
}

internal val LocalRowHeight = staticCompositionLocalOf { 94.dp }

/** 画面五行、基础声音六行平分内容区。空间不足、提示换行或字体较大时允许行增高并滚动。 */
@Composable
internal fun SettingRow(
    title: String,
    summary: String,
    modifier: Modifier = Modifier,
    note: String? = null,
    onNoteClick: (() -> Unit)? = null,
    control: @Composable () -> Unit,
) {
    val divider = Palette.Divider
    Row(
        modifier.fillMaxWidth().heightIn(min = LocalRowHeight.current)
            .drawBehind {
                drawLine(divider, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())
            }.padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Column(Modifier.weight(1f)) {
            RowHeader(title, summary)
            if (note != null) RowNote(note, onClick = onNoteClick)
        }
        control()
    }
}

@Composable
internal fun SwitchRow(
    title: String,
    summary: String,
    checked: Boolean,
    enabled: Boolean = true,
    note: String? = null,
    onNoteClick: (() -> Unit)? = null,
    action: (@Composable () -> Unit)? = null,
    onCheckedChange: (Boolean) -> Unit,
) {
    val colors = Palette
    val offset by animateDpAsState(if (checked) 26.dp else 0.dp, label = "switch")
    SettingRow(
        title, summary,
        Modifier.alpha(if (enabled) 1f else .55f)
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange),
        note, onNoteClick,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            action?.invoke()
            Box(
                Modifier.size(63.dp, 37.dp).clip(CircleShape)
                    .background(if (checked) colors.On else colors.SwitchOff)
                    .then(if (!checked) Modifier.relief(colors, 19.dp, inset = true) else Modifier)
                    .padding(4.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                Box(Modifier.offset { IntOffset(offset.roundToPx(), 0) }.size(29.dp).shadow(3.dp, CircleShape).background(Color.White))
            }
        }
    }
}

@Composable
internal fun ChoiceRow(
    title: String,
    summary: String,
    options: List<String>,
    selected: Int,
    icons: List<Int> = emptyList(),
    onSelect: (Int) -> Unit,
) {
    SettingRow(title, summary) {
        Segmented(options, selected, icons, onSelect)
    }
}

@Composable
private fun Segmented(options: List<String>, selected: Int, icons: List<Int>, onSelect: (Int) -> Unit) {
    val colors = Palette
    val dense = options.size > 4
    Row(
        Modifier.widthIn(max = if (LocalCarLayout.current.portrait) 432.dp else 610.dp)
            .track(colors).horizontalScroll(rememberScrollState()).padding(6.dp).selectableGroup(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        options.forEachIndexed { index, label ->
            val active = selected == index
            val color = if (active) colors.Accent else colors.Text2
            Row(
                Modifier.widthIn(min = if (dense) 67.dp else 92.dp).heightIn(min = 55.dp)
                    .then(if (active) Modifier.relief(colors, 15.dp, small = true) else Modifier)
                    .clip(RoundedCornerShape(15.dp))
                    .background(if (active) colors.Knob else Color.Transparent)
                    .selectable(active, role = Role.RadioButton) { onSelect(index) }
                    .padding(horizontal = if (dense) 10.dp else 18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(11.dp, Alignment.CenterHorizontally),
            ) {
                icons.getOrNull(index)?.let { CarIcon(it, color, Modifier.size(28.dp)) }
                Text(label, style = carText(20, FontWeight.Medium), color = color, maxLines = 1)
            }
        }
    }
}

@Composable
internal fun GroupRow(modifier: Modifier = Modifier, spacing: Dp = 0.dp, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth().padding(vertical = 15.dp),
        verticalArrangement = Arrangement.spacedBy(spacing),
        content = content,
    )
}

@Composable
internal fun RowHeader(title: String, summary: String? = null) {
    Text(title, style = carText(23, FontWeight.SemiBold, line = 29), color = Palette.Text)
    if (summary != null) {
        Spacer(Modifier.height(4.dp))
        Text(summary, style = carText(19, line = 27), color = Palette.Text2)
    }
}

@Composable
internal fun RowDescription(text: String, modifier: Modifier = Modifier, color: Color = Palette.Text2) {
    Text(text, style = carText(19, line = 30), color = color, modifier = modifier)
}

@Composable
internal fun RowNote(text: String, warn: Boolean = true, onClick: (() -> Unit)? = null) {
    val color = when {
        onClick != null -> Palette.Accent
        warn -> Palette.Warn
        else -> Palette.Text2
    }
    Text(
        text, style = carText(19, FontWeight.Medium, line = 28), color = color,
        modifier = Modifier.then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(vertical = 5.dp),
    )
}

@Composable
internal fun Note(text: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 20.dp)) {
        CarIcon(R.drawable.ic_info, Palette.Text2, Modifier.padding(top = 2.dp).size(27.dp))
        Spacer(Modifier.width(12.dp))
        RowDescription(text, Modifier.weight(1f))
    }
}
