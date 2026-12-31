package com.shunji.app.ui

import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shunji.app.R
import com.shunji.app.data.Categories
import com.shunji.app.data.Note
import com.shunji.app.util.ImageStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

@Composable
fun ShunjiIcon(
    resId: Int,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    size: Dp = 22.dp,
    tint: Color = LocalShunji.current.inkSoft,
) {
    Icon(
        painter = painterResource(resId),
        contentDescription = contentDescription,
        modifier = modifier.size(size),
        tint = tint,
    )
}

@Composable
fun TopIconButton(
    resId: Int,
    description: String,
    onClick: () -> Unit,
    tint: Color = LocalShunji.current.ink,
    enabled: Boolean = true,
) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        ShunjiIcon(
            resId,
            description,
            size = 22.dp,
            tint = if (enabled) tint else LocalShunji.current.inkSoft.copy(alpha = 0.35f),
        )
    }
}

@Composable
fun SealMark(size: Dp = 26.dp, fontSize: Int = 14) {
    val palette = LocalShunji.current
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.30f))
            .background(
                Brush.linearGradient(
                    colors = listOf(palette.accent, palette.accentDeep),
                )
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            "记",
            color = palette.paper,
            fontFamily = FontFamily.Serif,
            fontWeight = FontWeight.Bold,
            fontSize = fontSize.sp,
        )
    }
}

@Composable
fun BrandTitle(subtitle: String? = null) {
    val palette = LocalShunji.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        SealMark(size = 34.dp, fontSize = 18)
        Spacer(Modifier.width(11.dp))
        Column {
            Text(
                "瞬记",
                color = palette.ink,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.sp,
            )
            if (subtitle != null) {
                Text(
                    subtitle,
                    color = palette.inkSoft,
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
fun categoryAccent(category: String): Color {
    val palette = LocalShunji.current
    return when (category) {
        "工作" -> if (palette.dark) Color(0xFF8FA9D6) else Color(0xFF4E648C)
        "生活" -> palette.sage
        "感想" -> if (palette.dark) Color(0xFFD3A86A) else Color(0xFF8A6735)
        else -> if (palette.dark) Color(0xFFA79B8B) else Color(0xFF756C5E)
    }
}

@Composable
fun CategoryChip(
    category: String,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    small: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val palette = LocalShunji.current
    val accent = categoryAccent(category)
    val bg = if (selected) accent else accent.copy(alpha = 0.10f)
    val fg = if (selected) palette.paper else accent
    val dot = if (selected) palette.paper.copy(alpha = 0.9f) else accent
    Surface(
        modifier = modifier.then(
            if (onClick != null) Modifier.clip(RoundedCornerShape(50)).clickable(onClick = onClick)
            else Modifier
        ),
        shape = RoundedCornerShape(50),
        color = bg,
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = if (small) 9.dp else 12.dp,
                vertical = if (small) 3.dp else 5.dp,
            ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .size(if (small) 4.dp else 5.dp)
                    .clip(CircleShape)
                    .background(dot)
            )
            Spacer(Modifier.width(if (small) 5.dp else 6.dp))
            Text(
                category,
                color = fg,
                fontSize = if (small) 11.5.sp else 12.sp,
                fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                maxLines = 1,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CategoryFilterBar(
    selected: String?,
    onSelect: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalShunji.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = palette.surface,
        border = BorderStroke(1.dp, palette.line.copy(alpha = 0.65f)),
    ) {
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 9.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            ShunjiIcon(
                R.drawable.ic_tag,
                null,
                size = 15.dp,
                tint = palette.inkSoft.copy(alpha = 0.7f),
                modifier = Modifier.padding(top = 5.dp),
            )
            Surface(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable { onSelect(null) },
                shape = RoundedCornerShape(50),
                color = if (selected == null) palette.ink else Color.Transparent,
            ) {
                Text(
                    "全部",
                    color = if (selected == null) palette.paper else palette.inkSoft,
                    fontSize = 12.sp,
                    fontWeight = if (selected == null) FontWeight.Medium else FontWeight.Normal,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                )
            }
            Categories.all.forEach { category ->
                CategoryChip(
                    category = category,
                    selected = selected == category,
                    small = true,
                    onClick = {
                        onSelect(if (selected == category) null else category)
                    },
                )
            }
            if (selected != null) {
                Text(
                    "清除",
                    color = palette.accent,
                    fontSize = 12.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable { onSelect(null) }
                        .padding(horizontal = 9.dp, vertical = 6.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CategorySelector(
    selected: String?,
    onSelect: (String?) -> Unit,
    modifier: Modifier = Modifier,
    hint: String? = "可选",
    compact: Boolean = false,
) {
    val palette = LocalShunji.current
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 8.dp),
        verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 8.dp),
    ) {
        Text(
            "标签",
            color = palette.inkSoft,
            fontSize = if (compact) 12.sp else 13.sp,
            modifier = Modifier.padding(top = if (compact) 4.dp else 5.dp),
        )
        if (hint != null) {
            Text(
                hint,
                color = palette.inkSoft.copy(alpha = 0.65f),
                fontSize = if (compact) 11.sp else 12.sp,
                modifier = Modifier.padding(top = if (compact) 4.dp else 5.dp),
            )
            Spacer(Modifier.width(1.dp))
        }
        Categories.all.forEach { category ->
            CategoryChip(
                category = category,
                selected = selected == category,
                small = compact,
                onClick = {
                    onSelect(if (selected == category) null else category)
                },
            )
        }
        if (!compact && selected != null) {
            Text(
                "清除",
                color = palette.accent,
                fontSize = 11.5.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable { onSelect(null) }
                    .padding(horizontal = 6.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
fun ImageCountBadge(count: Int) {
    if (count <= 0) return
    val palette = LocalShunji.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(palette.paperDeep)
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        ShunjiIcon(R.drawable.ic_image, null, size = 13.dp, tint = palette.inkSoft)
        Spacer(Modifier.width(4.dp))
        Text("$count", color = palette.inkSoft, fontSize = 11.5.sp)
    }
}

@Composable
fun HighlightedText(
    text: String,
    query: String,
    modifier: Modifier = Modifier,
    color: Color = LocalShunji.current.ink,
    fontSize: Int = 16,
    maxLines: Int = 2,
    fontWeight: FontWeight = FontWeight.Normal,
    lineHeight: Int = 26,
    fontFamily: FontFamily = WenKaiFontFamily,
) {
    val palette = LocalShunji.current
    val annotated: AnnotatedString = if (query.isBlank()) {
        AnnotatedString(text)
    } else {
        buildAnnotatedString {
            val lower = text.lowercase(Locale.CHINA)
            val needle = query.trim().lowercase(Locale.CHINA)
            var start = 0
            while (needle.isNotEmpty()) {
                val index = lower.indexOf(needle, start)
                if (index < 0) break
                append(text.substring(start, index))
                pushStyle(
                    SpanStyle(
                        background = palette.accent.copy(alpha = 0.22f),
                        color = palette.accent,
                        fontWeight = FontWeight.SemiBold,
                    )
                )
                append(text.substring(index, (index + needle.length).coerceAtMost(text.length)))
                pop()
                start = (index + needle.length).coerceAtMost(text.length)
                if (start >= text.length) break
            }
            if (start < text.length) append(text.substring(start))
        }
    }
    Text(
        text = annotated,
        modifier = modifier,
        color = color,
        fontSize = fontSize.sp,
        lineHeight = lineHeight.sp,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        fontWeight = fontWeight,
        fontFamily = fontFamily,
    )
}

@Composable
fun NoteBodyPreview(note: Note, query: String = "", modifier: Modifier = Modifier) {
    HighlightedText(
        text = note.summary.ifBlank { "（图片记录）" },
        query = query,
        modifier = modifier,
        fontSize = 17,
        maxLines = 2,
        lineHeight = 28,
    )
}

@Composable
fun NoteMetaRow(
    note: Note,
    modifier: Modifier = Modifier,
    onCategoryClick: ((String) -> Unit)? = null,
) {
    val palette = LocalShunji.current
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            com.shunji.app.util.TimeFmt.listTime(note.createdAt),
            color = palette.inkSoft,
            fontSize = 12.sp,
        )
        note.source?.takeIf { it.isNotBlank() }?.let { source ->
            Text("·", color = palette.inkSoft, fontSize = 12.sp)
            Text(source, color = palette.inkSoft, fontSize = 12.sp, maxLines = 1)
        }
        note.category?.let { category ->
            CategoryChip(
                category = category,
                small = true,
                onClick = onCategoryClick?.let { callback -> { callback(category) } },
            )
        }
        ImageCountBadge(note.imageCount)
    }
}

@Composable
fun EmptyNotesIllustration(modifier: Modifier = Modifier) {
    val palette = LocalShunji.current
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(132.dp)) {
            val w = size.width
            val h = size.height
            drawRoundRect(
                color = palette.paperDeep,
                topLeft = Offset(w * 0.2f, h * 0.12f),
                size = androidx.compose.ui.geometry.Size(w * 0.6f, h * 0.74f),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(14.dp.toPx()),
            )
            drawRoundRect(
                color = palette.line,
                topLeft = Offset(w * 0.2f, h * 0.12f),
                size = androidx.compose.ui.geometry.Size(w * 0.6f, h * 0.74f),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(14.dp.toPx()),
                style = Stroke(width = 1.2.dp.toPx())
            )
            val left = w * 0.3f
            listOf(0.32f, 0.45f, 0.58f).forEachIndexed { index, p ->
                drawLine(
                    color = if (index == 0) palette.accent else palette.inkSoft.copy(alpha = 0.35f),
                    start = Offset(left, h * p),
                    end = Offset(w * (0.7f - index * 0.06f), h * p),
                    strokeWidth = 2.dp.toPx(),
                )
            }
            drawCircle(
                color = palette.accent,
                radius = 7.dp.toPx(),
                center = Offset(w * 0.72f, h * 0.16f)
            )
            drawCircle(color = palette.paper, radius = 2.4.dp.toPx(), center = Offset(w * 0.72f, h * 0.16f))
            drawLine(
                color = palette.inkSoft.copy(alpha = 0.25f),
                start = Offset(w * 0.08f, h * 0.92f),
                end = Offset(w * 0.92f, h * 0.92f),
                strokeWidth = 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 8f))
            )
        }
    }
}

@Composable
fun EmptyNotes(title: String, hint: String, modifier: Modifier = Modifier) {
    val palette = LocalShunji.current
    Column(
        modifier = modifier.fillMaxWidth().padding(vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        EmptyNotesIllustration()
        Spacer(Modifier.height(14.dp))
        Text(title, color = palette.ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(6.dp))
        Text(hint, color = palette.inkSoft, fontSize = 14.sp, lineHeight = 22.sp)
    }
}

@Composable
fun rememberNoteBitmap(path: String, maxEdge: Int = 700): Bitmap? {
    val bitmap by produceState<Bitmap?>(initialValue = null, path, maxEdge) {
        value = withContext(Dispatchers.IO) { ImageStore.loadBitmap(path, maxEdge) }
    }
    return bitmap
}

@Composable
fun NoteThumb(path: String, modifier: Modifier = Modifier, corner: Dp = 10.dp) {
    val palette = LocalShunji.current
    val bitmap = rememberNoteBitmap(path)
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(corner))
            .background(palette.paperDeep),
        contentAlignment = Alignment.Center
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = "图片附件",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        } else {
            ShunjiIcon(R.drawable.ic_image, null, size = 20.dp, tint = palette.inkSoft.copy(alpha = 0.5f))
        }
    }
}

@Composable
fun ThinDivider(modifier: Modifier = Modifier, color: Color = LocalShunji.current.line) {
    Box(modifier.fillMaxWidth().height(1.dp).background(color))
}

@Composable
fun PillChoice(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalShunji.current
    Surface(
        modifier = modifier.clip(RoundedCornerShape(50)).clickable(onClick = onClick),
        shape = RoundedCornerShape(50),
        color = if (selected) palette.ink else Color.Transparent,
        border = BorderStroke(1.dp, if (selected) palette.ink else palette.line),
    ) {
        Text(
            text,
            modifier = Modifier.padding(horizontal = 15.dp, vertical = 8.dp),
            color = if (selected) palette.paper else palette.inkSoft,
            fontSize = 13.sp,
        )
    }
}

@Composable
fun SelectionDot(selected: Boolean, modifier: Modifier = Modifier) {
    val palette = LocalShunji.current
    Box(
        modifier = modifier
            .size(24.dp)
            .clip(CircleShape)
            .background(if (selected) palette.accent else Color.Transparent)
            .border(
                width = 1.4.dp,
                color = if (selected) palette.accent else palette.inkSoft.copy(alpha = 0.5f),
                shape = CircleShape
            ),
        contentAlignment = Alignment.Center
    ) {
        if (selected) {
            ShunjiIcon(R.drawable.ic_check, null, size = 15.dp, tint = palette.paper)
        }
    }
}

@Composable
fun UndoBar(
    text: String,
    onUndo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalShunji.current
    val progress = androidx.compose.runtime.remember { Animatable(1f) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        progress.animateTo(0f, animationSpec = tween(5000, easing = LinearEasing))
    }
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = palette.ink,
        shadowElevation = 8.dp,
    ) {
        Column {
            Row(
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ShunjiIcon(R.drawable.ic_delete, null, size = 19.dp, tint = palette.paper.copy(alpha = 0.82f))
                Spacer(Modifier.width(10.dp))
                Text(text, color = palette.paper, fontSize = 14.5.sp, modifier = Modifier.weight(1f))
                Text(
                    "撤销",
                    color = palette.accent,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onUndo)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
            Box(
                Modifier
                    .fillMaxWidth(progress.value.coerceIn(0f, 1f))
                    .height(2.dp)
                    .background(palette.accent.copy(alpha = 0.85f))
            )
        }
    }
}

@Composable
fun ListFooter(text: String) {
    val palette = LocalShunji.current
    Box(Modifier.fillMaxWidth().padding(vertical = 20.dp), contentAlignment = Alignment.Center) {
        Text(text, color = palette.inkSoft.copy(alpha = 0.82f), fontSize = 12.5.sp)
    }
}

@Composable
fun BusyDialog(text: String) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = {},
        confirmButton = {},
        title = { Text(text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold) },
        text = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.material3.CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = LocalShunji.current.accent
                )
                Spacer(Modifier.width(10.dp))
                Text("请稍候…", color = LocalShunji.current.inkSoft, fontSize = 14.sp)
            }
        },
    )
}
