@file:OptIn(
    androidx.compose.foundation.ExperimentalFoundationApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class
)

package com.shunji.app.ui

import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.shunji.app.data.Note
import com.shunji.app.data.NoteCategories
import com.shunji.app.data.NoteRepository
import com.shunji.app.overlay.FloatingNoteService
import com.shunji.app.ui.theme.AppTheme
import com.shunji.app.ui.theme.NoteBodyStyle
import com.shunji.app.ui.theme.ShunjiColors
import com.shunji.app.ui.theme.WenKaiFontFamily
import com.shunji.app.ui.theme.categoryAccent
import com.shunji.app.util.hasChecklist
import com.shunji.app.util.parseChecklist
import com.shunji.app.util.toChecklistDraft
import com.shunji.app.util.toggleChecklistLine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun HomeScreen(
    repository: NoteRepository,
    sharedText: String?,
    onSharedTextConsumed: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val colors = AppTheme.colors
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val revision by repository.revision.collectAsState()
    val notes by produceState(initialValue = emptyList<Note>(), key1 = revision) {
        value = withContext(Dispatchers.IO) { repository.listNotes() }
    }

    var draft by rememberSaveable { mutableStateOf("") }
    var draftCategory by rememberSaveable { mutableStateOf(NoteCategories.first()) }
    var draftPinned by rememberSaveable { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var searchVisible by rememberSaveable { mutableStateOf(false) }
    var selectedFilter by rememberSaveable { mutableStateOf("全部") }
    var clipText by remember { mutableStateOf<String?>(null) }
    var dismissedClip by remember { mutableStateOf<String?>(null) }
    var selectedNote by remember { mutableStateOf<Note?>(null) }

    var overlayEnabled by remember { mutableStateOf(FloatingNoteService.isEnabled(context)) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                overlayEnabled = FloatingNoteService.isEnabled(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(revision) {
        val latest = runCatching {
            clipboard.getText()?.text?.toString()?.trim()
        }.getOrNull()
        clipText = latest?.takeIf { it.isNotBlank() && it.length <= 5000 }
    }

    LaunchedEffect(sharedText) {
        if (!sharedText.isNullOrBlank()) {
            draft = sharedText
            draftCategory = NoteCategories.first()
            draftPinned = false
            onSharedTextConsumed()
            snackbarHostState.showSnackbar("已把分享的文字放进速记框")
        }
    }

    val filters = remember { listOf("全部", "置顶") + NoteCategories }
    val filteredNotes = remember(notes, query, selectedFilter) {
        val keyword = query.trim()
        notes.filter { note ->
            val byFilter = when (selectedFilter) {
                "全部" -> true
                "置顶" -> note.pinned
                else -> note.category == selectedFilter
            }
            val byQuery = keyword.isEmpty() ||
                note.content.contains(keyword, ignoreCase = true) ||
                note.category.contains(keyword, ignoreCase = true)
            byFilter && byQuery
        }
    }

    val pendingClip = clipText?.takeIf { it != draft && it != dismissedClip }
    val today = remember { SimpleDateFormat("M月d日 EEEE", Locale.CHINA).format(Date()) }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            colors.surfaceAlt.copy(alpha = if (colors.isDark) 0.55f else 0.9f),
                            colors.background
                        )
                    )
                )
                .padding(innerPadding)
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
        ) {
            Header(
                today = today,
                onSearchClick = {
                    searchVisible = !searchVisible
                    if (!searchVisible) query = ""
                },
                onSettingsClick = onOpenSettings
            )

            AnimatedVisibility(visible = searchVisible || query.isNotBlank()) {
                SearchField(
                    query = query,
                    onQueryChange = { query = it },
                    onClose = {
                        query = ""
                        searchVisible = false
                    }
                )
            }

            AnimatedVisibility(visible = !overlayEnabled) {
                OverlayHintBanner(
                    onEnable = {
                        runCatching {
                            context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                        }
                    }
                )
            }

            ComposerCard(
                draft = draft,
                onDraftChange = { draft = it },
                category = draftCategory,
                onCategoryChange = { draftCategory = it },
                pinned = draftPinned,
                onPinnedChange = { draftPinned = it },
                clipText = pendingClip,
                onUseClip = {
                    pendingClip?.let { draft = it }
                },
                onDismissClip = { dismissedClip = pendingClip },
                saving = saving,
                onInsertChecklist = {
                    val base = draft.trimEnd('\n')
                    draft = when {
                        base.isBlank() -> "- [ ] "
                        base.lines().lastOrNull()?.trimStart()?.let {
                            it.startsWith("- [ ]") || it.startsWith("- [x]") || it.startsWith("- [X]")
                        } == true -> "$base\n- [ ] "
                        else -> "$base\n- [ ] "
                    }
                },
                onSave = {
                    val content = draft.trim()
                    if (content.isNotEmpty() && !saving) {
                        saving = true
                        scope.launch {
                            runCatching {
                                withContext(Dispatchers.IO) {
                                    repository.addNote(content, draftCategory, draftPinned)
                                }
                            }.onSuccess {
                                draft = ""
                                draftPinned = false
                                keyboard?.hide()
                                snackbarHostState.showSnackbar("已记下")
                            }.onFailure {
                                snackbarHostState.showSnackbar("保存失败，请再试一次")
                            }
                            saving = false
                        }
                    }
                }
            )

            Spacer(Modifier.height(14.dp))
            FilterRow(
                filters = filters,
                selected = selectedFilter,
                onSelected = { selectedFilter = it }
            )
            Spacer(Modifier.height(4.dp))

            val sectionTitle = when {
                query.isNotBlank() -> "搜索结果"
                selectedFilter != "全部" -> selectedFilter
                else -> "最近记录"
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = sectionTitle,
                    color = colors.textPrimary,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = FontFamily.SansSerif,
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp
                    )
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = "共 ${filteredNotes.size} 条",
                    color = colors.textMuted,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = FontFamily.SansSerif,
                        fontWeight = FontWeight.Medium
                    )
                )
            }

            if (filteredNotes.isEmpty()) {
                EmptyState(hasAnyNote = notes.isNotEmpty(), modifier = Modifier.weight(1f))
            } else {
                LazyVerticalStaggeredGrid(
                    columns = StaggeredGridCells.Fixed(2),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalItemSpacing = 12.dp
                ) {
                    items(filteredNotes, key = { it.id }) { note ->
                        NoteCard(
                            note = note,
                            onOpen = { selectedNote = note },
                            onTogglePin = {
                                scope.launch(Dispatchers.IO) { repository.togglePinned(note.id) }
                            },
                            onToggleChecklistLine = { lineIndex ->
                                scope.launch(Dispatchers.IO) {
                                    val latest = repository.getNote(note.id) ?: return@launch
                                    repository.updateContent(
                                        note.id,
                                        toggleChecklistLine(latest.content, lineIndex)
                                    )
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    selectedNote?.let { note ->
        NoteEditorSheet(
            note = note,
            onDismiss = { selectedNote = null },
            onSave = { content, category, pinned ->
                scope.launch {
                    withContext(Dispatchers.IO) {
                        repository.updateNote(note.id, content, category, pinned)
                    }
                    selectedNote = null
                }
            },
            onDelete = {
                scope.launch {
                    withContext(Dispatchers.IO) { repository.deleteNote(note.id) }
                    selectedNote = null
                }
            }
        )
    }
}

@Composable
private fun Header(
    today: String,
    onSearchClick: () -> Unit,
    onSettingsClick: () -> Unit
) {
    val colors = AppTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 12.dp, top = 10.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(RoundedCornerShape(15.dp))
                .background(
                    Brush.linearGradient(
                        listOf(Color(0xFFD98A63), colors.primary)
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "记",
                color = Color.White,
                fontSize = 24.sp,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = FontFamily.SansSerif
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "瞬记",
                color = colors.textPrimary,
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 26.sp,
                letterSpacing = 2.sp
            )
            Text(
                text = "$today · 把灵感轻轻放下",
                color = colors.textMuted,
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.Normal,
                fontSize = 11.5.sp
            )
        }
        IconButton(onClick = onSearchClick) {
            Icon(
                imageVector = Icons.Filled.Search,
                contentDescription = "搜索记录",
                tint = colors.textSecondary,
                modifier = Modifier.size(22.dp)
            )
        }
        IconButton(onClick = onSettingsClick) {
            Icon(
                imageVector = Icons.Filled.Settings,
                contentDescription = "设置",
                tint = colors.textSecondary,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
private fun SearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    onClose: () -> Unit
) {
    val colors = AppTheme.colors
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 2.dp),
        shape = RoundedCornerShape(18.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.cardBorder),
        shadowElevation = 1.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .padding(start = 14.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Filled.Search,
                contentDescription = null,
                tint = colors.textMuted,
                modifier = Modifier.size(19.dp)
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 10.dp)
            ) {
                if (query.isEmpty()) {
                    Text(
                        text = "搜索记录…",
                        color = colors.textMuted,
                        fontFamily = FontFamily.SansSerif,
                        fontSize = 14.sp
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    textStyle = TextStyle(
                        fontFamily = FontFamily.SansSerif,
                        fontSize = 14.sp,
                        color = colors.textPrimary
                    ),
                    cursorBrush = SolidColor(colors.primary)
                )
            }
            IconButton(onClick = onClose, modifier = Modifier.size(38.dp)) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "关闭搜索",
                    tint = colors.textSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun OverlayHintBanner(onEnable: () -> Unit) {
    val colors = AppTheme.colors
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        shape = RoundedCornerShape(18.dp),
        color = colors.accentSoft,
        border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.16f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 6.dp, top = 7.dp, bottom = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "悬浮速记还没开启",
                    color = colors.textPrimary,
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp
                )
                Text(
                    text = "开启后，在其他应用边上点一下就能记",
                    color = colors.textSecondary,
                    fontFamily = FontFamily.SansSerif,
                    fontSize = 11.5.sp
                )
            }
            TextButton(onClick = onEnable) {
                Text(
                    text = "去开启",
                    color = colors.primary,
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp
                )
            }
        }
    }
}

@Composable
private fun ComposerCard(
    draft: String,
    onDraftChange: (String) -> Unit,
    category: String,
    onCategoryChange: (String) -> Unit,
    pinned: Boolean,
    onPinnedChange: (Boolean) -> Unit,
    clipText: String?,
    onUseClip: () -> Unit,
    onDismissClip: () -> Unit,
    saving: Boolean,
    onInsertChecklist: () -> Unit,
    onSave: () -> Unit
) {
    val colors = AppTheme.colors
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        shape = RoundedCornerShape(28.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.cardBorder),
        shadowElevation = 3.dp,
        tonalElevation = 0.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 14.dp)
        ) {
            if (clipText != null) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = colors.surfaceAlt
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "剪贴板",
                            color = colors.textMuted,
                            fontFamily = FontFamily.SansSerif,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = clipText,
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 8.dp),
                            color = colors.textSecondary,
                            fontFamily = FontFamily.SansSerif,
                            fontSize = 12.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        TextButton(
                            onClick = onUseClip,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier.height(32.dp)
                        ) {
                            Text(
                                text = "带入",
                                color = colors.primary,
                                fontFamily = FontFamily.SansSerif,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.5.sp
                            )
                        }
                        IconButton(onClick = onDismissClip, modifier = Modifier.size(30.dp)) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "忽略剪贴板内容",
                                tint = colors.textMuted,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 124.dp, max = 210.dp)
            ) {
                if (draft.isEmpty()) {
                    Text(
                        text = "想到什么，先写下来…",
                        style = NoteBodyStyle.copy(
                            fontSize = 19.sp,
                            lineHeight = 30.sp,
                            color = colors.textMuted.copy(alpha = 0.78f)
                        )
                    )
                }
                BasicTextField(
                    value = draft,
                    onValueChange = onDraftChange,
                    modifier = Modifier.fillMaxWidth(),
                    textStyle = NoteBodyStyle.copy(color = colors.textPrimary),
                    cursorBrush = SolidColor(colors.primary)
                )
            }

            HorizontalDivider(
                modifier = Modifier.padding(top = 8.dp, bottom = 10.dp),
                color = colors.outline.copy(alpha = 0.75f)
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                NoteCategories.forEach { item ->
                    CategoryChip(
                        label = item,
                        selected = item == category,
                        accent = categoryAccent(item, colors.isDark),
                        showDot = true,
                        onClick = { onCategoryChange(item) }
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PinChip(
                    pinned = pinned,
                    onClick = { onPinnedChange(!pinned) }
                )
                TextButton(
                    onClick = onInsertChecklist,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                ) {
                    Text(
                        text = "＋ 清单",
                        color = colors.textSecondary,
                        fontFamily = FontFamily.SansSerif,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                Spacer(Modifier.weight(1f))
                Button(
                    onClick = onSave,
                    enabled = draft.isNotBlank() && !saving,
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.primary,
                        contentColor = colors.onPrimary,
                        disabledContainerColor = colors.surfaceStrong,
                        disabledContentColor = colors.textMuted
                    )
                ) {
                    Text(
                        text = if (saving) "保存中…" else "记下",
                        fontFamily = FontFamily.SansSerif,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun PinChip(pinned: Boolean, onClick: () -> Unit) {
    val colors = AppTheme.colors
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (pinned) colors.accentSoft else Color.Transparent,
        border = BorderStroke(
            1.dp,
            if (pinned) colors.primary.copy(alpha = 0.32f) else colors.outline
        )
    ) {
        Row(
            modifier = Modifier
                .height(34.dp)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Star,
                contentDescription = null,
                tint = if (pinned) colors.primary else colors.textMuted,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = if (pinned) "已置顶" else "置顶",
                color = if (pinned) colors.primary else colors.textSecondary,
                fontFamily = FontFamily.SansSerif,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun CategoryChip(
    label: String,
    selected: Boolean,
    accent: Color,
    showDot: Boolean,
    onClick: () -> Unit
) {
    val colors = AppTheme.colors
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = if (selected) accent.copy(alpha = if (colors.isDark) 0.20f else 0.13f) else colors.surface,
        border = BorderStroke(
            1.dp,
            if (selected) accent.copy(alpha = 0.48f) else colors.outline
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (showDot) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .background(accent, CircleShape)
                )
            }
            Text(
                text = label,
                color = if (selected) accent else colors.textSecondary,
                fontFamily = FontFamily.SansSerif,
                fontSize = 12.5.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
            )
        }
    }
}

@Composable
private fun FilterRow(
    filters: List<String>,
    selected: String,
    onSelected: (String) -> Unit
) {
    val colors = AppTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        filters.forEach { filter ->
            val accent = when (filter) {
                "全部" -> colors.primary
                "置顶" -> colors.warning
                else -> categoryAccent(filter, colors.isDark)
            }
            CategoryChip(
                label = filter,
                selected = filter == selected,
                accent = accent,
                showDot = filter != "全部",
                onClick = { onSelected(filter) }
            )
        }
    }
}

@Composable
private fun EmptyState(hasAnyNote: Boolean, modifier: Modifier = Modifier) {
    val colors = AppTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 36.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(76.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(colors.accentSoft),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "记",
                color = colors.primary,
                fontSize = 34.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = WenKaiFontFamily
            )
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = if (hasAnyNote) "这里暂时没有匹配的记录" else "还没有记录，写下第一条吧",
            color = colors.textPrimary,
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.SemiBold,
            fontSize = 16.sp,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = if (hasAnyNote) "换个关键词或分类，也许它就在别处。" else "灵感来的时候，记下它；想要安静的时候，翻开它。",
            color = colors.textMuted,
            fontFamily = FontFamily.SansSerif,
            fontSize = 13.sp,
            lineHeight = 21.sp,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun NoteCard(
    note: Note,
    onOpen: () -> Unit,
    onTogglePin: () -> Unit,
    onToggleChecklistLine: (Int) -> Unit
) {
    val colors = AppTheme.colors
    val accent = categoryAccent(note.category, colors.isDark)
    Surface(
        onClick = onOpen,
        shape = RoundedCornerShape(24.dp),
        color = colors.card,
        border = BorderStroke(1.dp, colors.cardBorder),
        shadowElevation = 1.dp,
        tonalElevation = 0.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 14.dp, top = 13.dp, bottom = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .background(accent, CircleShape)
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = note.category,
                    modifier = Modifier.weight(1f),
                    color = accent,
                    fontFamily = FontFamily.SansSerif,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onTogglePin),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Star,
                        contentDescription = if (note.pinned) "取消置顶" else "置顶",
                        tint = if (note.pinned) colors.primary else colors.outlineStrong,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
            Spacer(Modifier.height(6.dp))

            if (hasChecklist(note.content)) {
                ChecklistPreview(
                    content = note.content,
                    onToggleLine = onToggleChecklistLine
                )
            } else {
                Text(
                    text = note.content.trim(),
                    style = NoteBodyStyle.copy(
                        fontSize = 16.sp,
                        lineHeight = 25.sp,
                        color = colors.textPrimary
                    ),
                    maxLines = 12,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = formatStamp(note.updatedAt),
                    color = colors.textMuted,
                    fontFamily = FontFamily.SansSerif,
                    fontSize = 10.5.sp
                )
                if (note.pinned) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "置顶",
                        color = colors.primary.copy(alpha = 0.8f),
                        fontFamily = FontFamily.SansSerif,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
private fun ChecklistPreview(
    content: String,
    onToggleLine: (Int) -> Unit
) {
    val colors = AppTheme.colors
    val lines = remember(content) { parseChecklist(content) }
    val visible = remember(lines) { lines.filter { it.isChecklist || it.text.isNotBlank() } }
    val shown = if (visible.size > 7) visible.take(7) else visible
    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
        shown.forEach { line ->
            if (line.isChecklist) {
                ChecklistRow(
                    text = line.text.ifBlank { "待办事项" },
                    checked = line.checked,
                    onClick = { onToggleLine(line.lineIndex) }
                )
            } else {
                Text(
                    text = line.text,
                    style = NoteBodyStyle.copy(
                        fontSize = 16.sp,
                        lineHeight = 24.sp,
                        color = colors.textPrimary
                    ),
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (visible.size > shown.size) {
            Text(
                text = "还有 ${visible.size - shown.size} 行…",
                color = colors.textMuted,
                fontFamily = FontFamily.SansSerif,
                fontSize = 10.5.sp,
                modifier = Modifier.padding(top = 3.dp)
            )
        }
    }
}

@Composable
private fun ChecklistRow(
    text: String,
    checked: Boolean,
    onClick: () -> Unit
) {
    val colors = AppTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .padding(top = 4.dp)
                .size(17.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(if (checked) colors.primary else Color.Transparent)
                .border(
                    width = 1.4.dp,
                    color = if (checked) colors.primary else colors.outlineStrong,
                    shape = RoundedCornerShape(5.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            if (checked) {
                Text(
                    text = "✓",
                    color = colors.onPrimary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 12.sp
                )
            }
        }
        Spacer(Modifier.width(7.dp))
        Text(
            text = text,
            style = NoteBodyStyle.copy(
                fontSize = 16.sp,
                lineHeight = 24.sp,
                color = if (checked) colors.textMuted else colors.textPrimary,
                textDecoration = if (checked) TextDecoration.LineThrough else TextDecoration.None
            ),
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun NoteEditorSheet(
    note: Note,
    onDismiss: () -> Unit,
    onSave: (String, String, Boolean) -> Unit,
    onDelete: () -> Unit
) {
    val colors = AppTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val keyboard = LocalSoftwareKeyboardController.current
    var content by remember(note.id) { mutableStateOf(note.content) }
    var category by remember(note.id) { mutableStateOf(note.category) }
    var pinned by remember(note.id) { mutableStateOf(note.pinned) }
    var confirmDelete by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surface,
        contentColor = colors.textPrimary,
        shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 12.dp, bottom = 6.dp)
                    .size(width = 42.dp, height = 4.dp)
                    .clip(RoundedCornerShape(50))
                    .background(colors.outlineStrong)
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(start = 20.dp, end = 20.dp, bottom = 18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "编辑记录",
                    modifier = Modifier.weight(1f),
                    color = colors.textPrimary,
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp
                )
                IconButton(onClick = { confirmDelete = true }) {
                    Icon(
                        imageVector = Icons.Filled.Delete,
                        contentDescription = "删除记录",
                        tint = colors.textMuted,
                        modifier = Modifier.size(21.dp)
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "关闭",
                        tint = colors.textSecondary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                color = colors.background,
                border = BorderStroke(1.dp, colors.outline.copy(alpha = 0.8f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 176.dp, max = 330.dp)
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    if (content.isEmpty()) {
                        Text(
                            text = "写下此刻的想法…",
                            style = NoteBodyStyle.copy(
                                fontSize = 18.sp,
                                lineHeight = 29.sp,
                                color = colors.textMuted.copy(alpha = 0.78f)
                            )
                        )
                    }
                    BasicTextField(
                        value = content,
                        onValueChange = { content = it },
                        modifier = Modifier.fillMaxWidth(),
                        textStyle = NoteBodyStyle.copy(color = colors.textPrimary),
                        cursorBrush = SolidColor(colors.primary)
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                NoteCategories.forEach { item ->
                    CategoryChip(
                        label = item,
                        selected = item == category,
                        accent = categoryAccent(item, colors.isDark),
                        showDot = true,
                        onClick = { category = item }
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PinChip(pinned = pinned, onClick = { pinned = !pinned })
                TextButton(
                    onClick = { content = toChecklistDraft(content) },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                ) {
                    Text(
                        text = "转为清单",
                        color = colors.textSecondary,
                        fontFamily = FontFamily.SansSerif,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                Spacer(Modifier.weight(1f))
                Button(
                    onClick = {
                        val updated = content.trim()
                        if (updated.isNotEmpty()) {
                            keyboard?.hide()
                            onSave(updated, category, pinned)
                        }
                    },
                    enabled = content.isNotBlank(),
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.primary,
                        contentColor = colors.onPrimary,
                        disabledContainerColor = colors.surfaceStrong,
                        disabledContentColor = colors.textMuted
                    )
                ) {
                    Text(
                        text = "保存修改",
                        fontFamily = FontFamily.SansSerif,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = colors.surface,
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textSecondary,
            title = {
                Text(
                    text = "删除这条记录？",
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "删除后无法恢复。记录只保存在这台手机上。",
                    fontFamily = FontFamily.SansSerif
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDelete = false
                        onDelete()
                    }
                ) {
                    Text("删除", color = colors.primary, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) {
                    Text("取消", color = colors.textSecondary)
                }
            }
        )
    }
}

private fun formatStamp(timestamp: Long): String {
    val target = Calendar.getInstance().apply { timeInMillis = timestamp }
    val now = Calendar.getInstance()
    val sameDay = target.get(Calendar.YEAR) == now.get(Calendar.YEAR) &&
        target.get(Calendar.DAY_OF_YEAR) == now.get(Calendar.DAY_OF_YEAR)
    val pattern = when {
        sameDay -> "HH:mm"
        target.get(Calendar.YEAR) == now.get(Calendar.YEAR) -> "M月d日 HH:mm"
        else -> "yyyy年M月d日"
    }
    return SimpleDateFormat(pattern, Locale.CHINA).format(Date(timestamp))
}
