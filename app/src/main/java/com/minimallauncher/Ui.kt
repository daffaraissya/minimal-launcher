package com.minimallauncher

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

val White = Color.White
val Gray = Color(0xFF9A9A9A)
val Dim = Color(0xFF8C8C8C)
val SheetColor = Color(0xFF1A1A1A)
val Hanken = FontFamily(Font(R.font.hanken_regular), Font(R.font.hanken_medium, FontWeight.Medium))

@Composable
fun T(
    text: String,
    size: Int,
    modifier: Modifier = Modifier,
    color: Color = White,
    align: TextAlign? = null,
    maxLines: Int = Int.MAX_VALUE,
) {
    Text(
        text, modifier, color = color, textAlign = align, maxLines = maxLines, overflow = TextOverflow.Ellipsis,
        style = TextStyle(
            fontFamily = Hanken, fontSize = size.sp, lineHeight = (if (size >= 40) 1.08f else 1.35f).em,
            letterSpacing = (if (size >= 30) -0.01f else 0f).em,
        ),
    )
}

/** One line of a list: a name on the left, its value in gray on the right. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Line(
    label: String,
    value: String = "",
    size: Int = 20,
    color: Color = White,
    valueColor: Color = Gray,
    height: Dp = 50.dp,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().combinedClickable(onLongClick = onLongClick, onClick = onClick).heightIn(min = height).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        T(label, size, Modifier.weight(1f), color, maxLines = 2)
        if (value.isNotEmpty()) T(value, 15, color = valueColor, maxLines = 1)
    }
}

/** A plain word that acts as a button. */
@Composable
fun Word(text: String, size: Int, modifier: Modifier = Modifier, color: Color = White, onClick: () -> Unit) {
    Box(modifier.clickable(onClick = onClick).heightIn(min = 52.dp), contentAlignment = Alignment.CenterStart) { T(text, size, color = color) }
}

/** A page with a way back at the top. The content sets its own scrolling. */
@Composable
fun Page(back: String, title: String, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().background(Color.Black).windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 28.dp).padding(top = 8.dp)) {
        Word(back, 16, color = Gray, onClick = onBack)
        T(title, 30)
        Spacer(Modifier.padding(top = 10.dp))
        content()
    }
}

@Composable
fun SheetFrame(title: String, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val quiet = remember { MutableInteractionSource() }
    Column(Modifier.fillMaxSize().background(Color(0xB8000000)).imePadding()) {
        Box(
            Modifier.weight(1f).fillMaxWidth()
                .clickable(quiet, indication = null, onClickLabel = "Close", onClick = onClose)
                .semantics { contentDescription = "Close menu" },
        )
        Column(
            Modifier.fillMaxWidth().background(SheetColor).pointerInput(Unit) { detectTapGestures { } }.windowInsetsPadding(WindowInsets.navigationBars)
                .verticalScroll(rememberScrollState()).padding(horizontal = 28.dp, vertical = 24.dp),
        ) {
            T(title, 24, Modifier.padding(bottom = 8.dp))
            content()
        }
    }
}

@Composable
fun Field(
    value: String,
    onValue: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    size: Int = 30,
    keyboard: KeyboardOptions = KeyboardOptions.Default,
    onDone: () -> Unit = {},
) {
    BasicTextField(
        value, onValue,
        modifier.fillMaxWidth().semantics { contentDescription = label }
            .drawBehind { drawLine(Color(0xFF6E6E6E), Offset(0f, this.size.height), Offset(this.size.width, this.size.height), 1.dp.toPx()) }
            .padding(vertical = 10.dp),
        textStyle = TextStyle(color = White, fontFamily = Hanken, fontSize = size.sp),
        singleLine = true, keyboardOptions = keyboard,
        keyboardActions = KeyboardActions(onAny = { onDone() }),
        cursorBrush = SolidColor(White),
    )
}
