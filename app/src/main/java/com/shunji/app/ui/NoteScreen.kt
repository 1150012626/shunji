package com.shunji.app.ui

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.shunji.app.R
import com.shunji.app.data.Draft
import com.shunji.app.data.LocalImage
import com.shunji.app.data.Note
import com.shunji.app.data.NoteKind
import com.shunji.app.data.Categories
import com.shunji.app.data.NoteStore
import com.shunji.app.service.FloatingService
import com.shunji.app.data.Checklist
import com.shunji.app.util.ImageStore
import com.shunji.app.util.TimeFmt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun NoteScreen(
    store: NoteStore,
    overlay: Boolean,
    active: Boolean,
    share: SharePayload?,
    onShareConsumed: () -> Unit,
    prefill: NotePrefill?,
    onPrefillConsumed: () -> Unit,
    onClose: () -> Unit,
    onOpenHistory: (Boolean) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenDetail: (Long) -> Unit,
    onQuickDelete: (Long) -> Unit,
    onVisibleIds: (List<Long>) -> Unit,
    onExportAll: () -> Unit,
    onRequestClearAll: () -> Unit,
    onMessage: (String) -> Unit,
) {
    val palette = LocalShunji.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }
    val listState = rememberLazyListState()
    val configuration = LocalConfiguration.current
    val landscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    val recent by store.recent.collectAsState()
    val total by store.total.collectAsState()
    val hasMore by store.hasMore.collectAsState()
    val homeLoaded by store.homeLoaded.collectAsState()
    val draft by store.draft.collectAsState()
    val selecting by store.selecting.collectAsState()
    val selection by store.selection.collectAsState()
    val settings by store.prefs.state.collectAsState()
    val selectedCategory by store.categoryFilter.collectAsState()

    var text by rememberSaveable { mutableStateOf("") }
    var kind by rememberSaveable { mutableStateOf(NoteKind.TEXT.code) }
    var category by rememberSaveable { mutableStateOf<String?>(null) }
    var source by rememberSaveable { mutableStateOf<String?>(null) }
    var fromShare by rememberSaveable { mutableStateOf(false) }
    var dirty by rememberSaveable { mutableStateOf(false) }
    var draftDismissed by rememberSaveable { mutableStateOf(false) }
    var lastDraftAt by rememberSaveable { mutableStateOf(0L) }
    var saving by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }
    var highlightId by remember { mutableStateOf(0L) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var showDiscardDialog by remember { mutableStateOf(false) }
    var bannerDismissed by rememberSaveable { mutableStateOf(false) }
    var accessibilityEnabled by remember {
        mutableStateOf(FloatingService.isAccessibilityEnabled(context))
    }
    var cameraFile by remember { mutableStateOf<File?>(null) }
    var loadingMore by remember { mutableStateOf(false) }
    var showFullScreenEditor by remember { mutableStateOf(false) }

    val pendingImages = rememberSaveable(
        saver = listSaver(
            save = { list -> list.map { "${it.path}\u0001${it.width}\u0001${it.height}" } },
            restore = { encoded ->
                encoded.mapNotNull { item ->
                    val parts = item.split('\u0001')
                    if (parts.size == 3) LocalImage(parts[0], parts[1].toIntOrNull() ?: 0, parts[2].toIntOrNull() ?: 0)
                    else null
                }.toMutableStateList()
            }
        )
    ) { mutableStateListOf<LocalImage>() }

    val latestText by rememberUpdatedState(text)
    val latestKind by rememberUpdatedState(kind)
    val latestCategory by rememberUpdatedState(category)
    val latestSource by rememberUpdatedState(source)
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    if (latestText.isNotBlank()) {
                        store.saveDraft(latestText, latestKind, latestCategory, latestSource)
                    }
                }

                Lifecycle.Event.ON_RESUME -> {
                    accessibilityEnabled = FloatingService.isAccessibilityEnabled(context)
                }

                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(active) {
        if (active) {
            delay(160)
            runCatching { focusRequester.requestFocus() }
            keyboard?.show()
        } else {
            keyboard?.hide()
        }
    }

    LaunchedEffect(share?.token) {
        val payload = share ?: return@LaunchedEffect
        if (payload.text.isNotBlank()) {
            text = if (text.isBlank()) payload.text else text.trimEnd() + "\n\n" + payload.text
            dirty = true
        }
        if (payload.source != null) source = payload.source
        fromShare = true
        draftDismissed = true
        if (payload.imageUris.isNotEmpty()) {
            importing = true
            val imported = withContext(Dispatchers.IO) {
                payload.imageUris.mapNotNull { uri -> ImageStore.importUri(context, uri) }
            }
            pendingImages.addAll(imported)
            importing = false
            if (imported.isEmpty()) onMessage("分享的图片读取失败")
        }
        onShareConsumed()
        if (active) {
            delay(80)
            runCatching { focusRequester.requestFocus() }
            keyboard?.show()
        }
    }

    LaunchedEffect(prefill?.token) {
        val payload = prefill ?: return@LaunchedEffect
        text = if (text.isBlank()) payload.text else text.trimEnd() + "\n\n" + payload.text
        dirty = true
        draftDismissed = true
        onPrefillConsumed()
        if (active) {
            delay(80)
            runCatching { focusRequester.requestFocus() }
            keyboard?.show()
        }
    }

    LaunchedEffect(text, kind, category, source) {
        if (text.isBlank()) {
            if (dirty) {
                store.clearDraft()
                lastDraftAt = 0L
            }
            return@LaunchedEffect
        }
        delay(2000)
        store.saveDraft(text, kind, category, source)
        lastDraftAt = System.currentTimeMillis()
    }

    LaunchedEffect(active, recent) {
        if (active) onVisibleIds(recent.map { it.id })
    }


    fun addLocalImages(uris: List<Uri>) {
        if (uris.isEmpty()) return
        scope.launch {
            importing = true
            val imported = withContext(Dispatchers.IO) {
                uris.mapNotNull { uri -> ImageStore.importUri(context, uri) }
            }
            pendingImages.addAll(imported)
            importing = false
            if (imported.isEmpty()) onMessage("图片读取失败，请换一张试试")
            else dirty = true
        }
    }

    val imagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetMultipleContents()
    ) { uris ->
        if (uris.isNotEmpty()) addLocalImages(uris)
    }

    val takePicture = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { success ->
        val file = cameraFile
        cameraFile = null
        if (success && file != null) {
            scope.launch {
                importing = true
                val imported = withContext(Dispatchers.IO) { ImageStore.importFile(context, file) }
                if (imported != null) {
                    pendingImages.add(imported)
                    dirty = true
                } else {
                    onMessage("照片保存失败")
                }
                importing = false
                file.delete()
            }
        }
    }

    fun takePhoto() {
        try {
            val file = ImageStore.cameraTemp(context)
            cameraFile = file
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.files",
                file
            )
            takePicture.launch(uri)
        } catch (t: Throwable) {
            onMessage("没有找到可用的相机")
        }
    }

    fun paste() {
        val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = manager.primaryClip ?: return onMessage("剪贴板是空的")
        if (clip.itemCount == 0) return onMessage("剪贴板是空的")
        val item = clip.getItemAt(0)
        val uri = runCatching { item.uri }.getOrNull()
        if (uri != null) {
            addLocalImages(listOf(uri))
            return
        }
        val plain = item.coerceToText(context)?.toString().orEmpty()
        if (plain.isBlank()) {
            onMessage("剪贴板里没有可粘贴的文字或图片")
        } else {
            text = if (text.isBlank()) plain else text + plain
            dirty = true
        }
    }

    fun scrollHomeTop() {
        scope.launch {
            delay(80)
            runCatching { listState.scrollToItem(0) }
        }
    }

    fun selectCategoryFilter(value: String) {
        store.toggleCategory(value)
        scrollHomeTop()
    }

    fun save() {
        if (saving) return
        if (text.isBlank() && pendingImages.isEmpty()) {
            runCatching { focusRequester.requestFocus() }
            onMessage("先写点什么再记下")
            return
        }
        saving = true
        scope.launch {
            try {
                val id = store.saveNote(text, kind, category, source, pendingImages.toList())
                if (store.categoryFilter.value != null && store.categoryFilter.value != category) {
                    store.clearCategoryFilter()
                    val label = category?.let { "「$it」" } ?: "未选标签"
                    onMessage("新记录为$label，已切回全部")
                }
                text = ""
                category = null
                pendingImages.clear()
                source = null
                fromShare = false
                dirty = false
                draftDismissed = false
                lastDraftAt = 0L
                highlightId = id
                runCatching { listState.animateScrollToItem(0) }
                runCatching { focusRequester.requestFocus() }
                keyboard?.show()
                delay(1200)
                if (highlightId == id) highlightId = 0L
            } catch (t: Throwable) {
                onMessage("保存失败，请重试")
            } finally {
                saving = false
            }
        }
    }

    fun closeNow() {
        if (text.isNotBlank()) {
            store.saveDraftBlocking(text, kind, category, source)
        } else if (dirty) {
            store.clearDraftBlocking()
        }
        onClose()
    }

    fun requestClose() {
        if (saving) {
            onMessage("正在保存，请稍候")
            return
        }
        if (pendingImages.isNotEmpty() || (fromShare && text.isNotBlank())) {
            showDiscardDialog = true
        } else {
            closeNow()
        }
    }

    BackHandler(enabled = active) {
        if (selecting) store.setSelecting(false) else requestClose()
    }

    fun restoreDraft(d: Draft) {
        text = d.content
        kind = d.kind
        category = d.category
        source = d.source
        dirty = true
        draftDismissed = true
        runCatching { focusRequester.requestFocus() }
        keyboard?.show()
    }

    Column(Modifier.fillMaxSize()) {
        NoteTopBar(
            overlay = overlay,
            onClose = { requestClose() },
            onSearch = { onOpenHistory(true) },
            onHistory = { onOpenHistory(false) },
            onToggleMenu = { showMoreMenu = !showMoreMenu },
            menuExpanded = showMoreMenu,
            onDismissMenu = { showMoreMenu = false },
            onMultiSelect = {
                showMoreMenu = false
                keyboard?.hide()
                store.setSelecting(true)
            },
            onSettings = {
                showMoreMenu = false
                onOpenSettings()
            },
            onExportAll = {
                showMoreMenu = false
                onExportAll()
            },
            onClearAll = {
                showMoreMenu = false
                onRequestClearAll()
            },
            onSwipeDown = { requestClose() },
        )

        if (!overlay && settings.ballEnabled && !accessibilityEnabled && !bannerDismissed) {
            PermissionBanner(
                onOpen = { FloatingService.openAccessibilitySettings(context) },
                onDismiss = { bannerDismissed = true },
            )
        }

        if (landscape) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                InputCard(
                    modifier = Modifier
                        .weight(0.45f),
                    text = text,
                    onTextChange = {
                        text = it
                        dirty = true
                    },
                    kind = kind,
                    onKindChange = { kind = it },
                    placeholder = if (kind == NoteKind.CHECKLIST.code) "一行一件，写完记下" else "想到什么，先写下来",
                    focusRequester = focusRequester,
                    saving = saving,
                    importing = importing,
                    lastDraftAt = lastDraftAt,
                    draft = draft,
                    showDraftBanner = draft != null && text.isBlank() && !draftDismissed && active,
                    onRestoreDraft = { draft?.let { restoreDraft(it) } },
                    onDismissDraft = { draftDismissed = true },
                    pendingImages = pendingImages,
                    onRemoveImage = {
                        pendingImages.remove(it)
                        ImageStore.delete(it.path)
                    },
                    onPickImage = {
                        runCatching { imagePicker.launch("image/*") }
                            .onFailure { onMessage("没有找到可用的相册") }
                    },
                    onTakePhoto = { takePhoto() },
                    onPaste = { paste() },
                    onSave = { save() },
                    onOpenFullScreen = { showFullScreenEditor = true },
                    category = category,
                    onCategoryChange = { category = it },
                )
                RecentArea(
                    modifier = Modifier
                        .weight(0.55f)
                        .fillMaxSize(),
                    notes = recent,
                    total = total,
                    hasMore = hasMore,
                    homeLoaded = homeLoaded,
                    selectedCategory = selectedCategory,
                    onSelectCategory = { value ->
                        if (value == null) {
                            store.clearCategoryFilter()
                            scrollHomeTop()
                        } else {
                            selectCategoryFilter(value)
                        }
                    },
                    loadingMore = loadingMore,
                    onLoadMore = {
                        if (!loadingMore) {
                            loadingMore = true
                            store.loadMore()
                            scope.launch {
                                delay(650)
                                loadingMore = false
                            }
                        }
                    },
                    selecting = selecting,
                    selection = selection,
                    highlightId = highlightId,
                    listState = listState,
                    onOpenDetail = onOpenDetail,
                    onLongPress = { id -> store.enterSelection(id) },
                    onToggle = { id -> store.toggleSelection(id) },
                    onDelete = onQuickDelete,
                    onOpenHistory = { onOpenHistory(false) },
                )
            }
        } else {
            InputCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                text = text,
                onTextChange = {
                    text = it
                    dirty = true
                },
                kind = kind,
                onKindChange = { kind = it },
                placeholder = if (kind == NoteKind.CHECKLIST.code) "一行一件，写完记下" else "想到什么，先写下来",
                focusRequester = focusRequester,
                saving = saving,
                importing = importing,
                lastDraftAt = lastDraftAt,
                draft = draft,
                showDraftBanner = draft != null && text.isBlank() && !draftDismissed && active,
                onRestoreDraft = { draft?.let { restoreDraft(it) } },
                onDismissDraft = { draftDismissed = true },
                pendingImages = pendingImages,
                onRemoveImage = {
                        pendingImages.remove(it)
                        ImageStore.delete(it.path)
                    },
                onPickImage = { imagePicker.launch("image/*") },
                onTakePhoto = { takePhoto() },
                onPaste = { paste() },
                onSave = { save() },
                onOpenFullScreen = { showFullScreenEditor = true },
                category = category,
                onCategoryChange = { category = it },
            )
            RecentArea(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                notes = recent,
                total = total,
                hasMore = hasMore,
                homeLoaded = homeLoaded,
                selectedCategory = selectedCategory,
                onSelectCategory = { value ->
                    if (value == null) {
                        store.clearCategoryFilter()
                        scrollHomeTop()
                    } else {
                        selectCategoryFilter(value)
                    }
                },
                loadingMore = loadingMore,
                onLoadMore = {
                    if (!loadingMore) {
                        loadingMore = true
                        store.loadMore()
                        scope.launch {
                            delay(650)
                            loadingMore = false
                        }
                    }
                },
                selecting = selecting,
                selection = selection,
                highlightId = highlightId,
                listState = listState,
                onOpenDetail = onOpenDetail,
                onLongPress = { id -> store.enterSelection(id) },
                onToggle = { id -> store.toggleSelection(id) },
                onDelete = onQuickDelete,
                onOpenHistory = { onOpenHistory(false) },
            )
        }
    }

    if (showDiscardDialog) {
        val hasImages = pendingImages.isNotEmpty()
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            title = { Text(if (hasImages) "保留这次尚未保存的图片？" else "保留这次分享的内容？") },
            text = {
                Text(
                    if (hasImages) "图片需要随记录一起保存。返回会把文字和图片存成一条新记录，或直接丢弃。"
                    else "返回会把尚未保存的内容留作草稿，下次打开可以恢复。",
                    color = palette.inkSoft
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (hasImages) {
                        if (saving || importing) return@TextButton
                        saving = true
                        scope.launch {
                            try {
                                store.saveNote(text, kind, category, source, pendingImages.toList())
                                if (store.categoryFilter.value != null &&
                                    store.categoryFilter.value != category
                                ) {
                                    store.clearCategoryFilter()
                                }
                                showDiscardDialog = false
                                onClose()
                            } catch (t: Throwable) {
                                onMessage("保存失败，请重试")
                                saving = false
                            }
                        }
                    } else {
                        showDiscardDialog = false
                        store.saveDraftBlocking(text, kind, category, source)
                        onClose()
                    }
                }) {
                    Text(
                        if (hasImages) "保存记录" else "留作草稿",
                        color = palette.accent,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showDiscardDialog = false
                    store.clearDraftBlocking()
                    text = ""
                    pendingImages.forEach { ImageStore.delete(it.path) }
                    pendingImages.clear()
                    source = null
                    fromShare = false
                    onClose()
                }) { Text("丢弃", color = palette.inkSoft) }
            },
            containerColor = palette.surface,
            titleContentColor = palette.ink,
        )
    }


    if (showFullScreenEditor) {
        FullScreenNoteEditor(
            text = text,
            category = category,
            onTextChange = {
                text = it
                dirty = true
            },
            onClose = {
                showFullScreenEditor = false
                runCatching { focusRequester.requestFocus() }
                keyboard?.show()
            },
            onSave = {
                showFullScreenEditor = false
                save()
            },
        )
    }
}

@Composable
private fun NoteTopBar(
    overlay: Boolean,
    onClose: () -> Unit,
    onSearch: () -> Unit,
    onHistory: () -> Unit,
    onToggleMenu: () -> Unit,
    menuExpanded: Boolean,
    onDismissMenu: () -> Unit,
    onMultiSelect: () -> Unit,
    onSettings: () -> Unit,
    onExportAll: () -> Unit,
    onClearAll: () -> Unit,
    onSwipeDown: () -> Unit,
) {
    val palette = LocalShunji.current
    Column(
        modifier = if (overlay) {
            Modifier.pointerInput(Unit) {
                var total = 0f
                detectVerticalDragGestures(
                    onDragEnd = {
                        if (total > 70.dp.toPx()) onSwipeDown()
                        total = 0f
                    },
                    onVerticalDrag = { _, drag -> total += drag }
                )
            }
        } else Modifier
    ) {
        if (overlay) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    Modifier
                        .width(38.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(palette.inkSoft.copy(alpha = 0.28f))
                )
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .padding(start = 6.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TopIconButton(R.drawable.ic_back, if (overlay) "收起速记" else "返回", onClose)
            Spacer(Modifier.width(2.dp))
            BrandTitle()
            Spacer(Modifier.weight(1f))
            TopIconButton(R.drawable.ic_search, "搜索记录", onSearch)
            TopIconButton(R.drawable.ic_history, "历史记录", onHistory)
            Box {
                TopIconButton(R.drawable.ic_more, "更多", onToggleMenu)
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = onDismissMenu,
                ) {
                    DropdownMenuItem(
                        text = { Text("多选记录") },
                        leadingIcon = { ShunjiIcon(R.drawable.ic_select_all, null, size = 19.dp) },
                        onClick = onMultiSelect,
                    )
                    DropdownMenuItem(
                        text = { Text("设置") },
                        leadingIcon = { ShunjiIcon(R.drawable.ic_settings, null, size = 19.dp) },
                        onClick = onSettings,
                    )
                    DropdownMenuItem(
                        text = { Text("导出全部记录") },
                        leadingIcon = { ShunjiIcon(R.drawable.ic_download, null, size = 19.dp) },
                        onClick = onExportAll,
                    )
                    DropdownMenuItem(
                        text = { Text("清空全部数据", color = palette.accent) },
                        leadingIcon = { ShunjiIcon(R.drawable.ic_delete, null, size = 19.dp, tint = palette.accent) },
                        onClick = onClearAll,
                    )
                }
            }
        }
    }
}

@Composable
private fun PermissionBanner(onOpen: () -> Unit, onDismiss: () -> Unit) {
    val palette = LocalShunji.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(palette.accentSoft)
            .padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ShunjiIcon(R.drawable.ic_info, null, size = 18.dp, tint = palette.accent)
        Spacer(Modifier.width(9.dp))
        Text(
            "悬浮球需先开启无障碍服务，不会读取屏幕内容，也不会在通知栏显示常驻通知",
            color = palette.ink,
            fontSize = 13.sp,
            lineHeight = 19.sp,
            modifier = Modifier.weight(1f)
        )
        Text(
            "去开启",
            color = palette.accent,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickableNoRipple(onOpen)
                .padding(horizontal = 9.dp, vertical = 6.dp)
        )
        Box(
            Modifier
                .size(28.dp)
                .clip(CircleShape)
                .clickableNoRipple(onDismiss),
            contentAlignment = Alignment.Center
        ) {
            ShunjiIcon(R.drawable.ic_close, "关闭提示", size = 14.dp, tint = palette.inkSoft)
        }
    }
}

private fun Modifier.clickableNoRipple(onClick: () -> Unit): Modifier =
    this.clickable(onClick = onClick)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun InputCard(
    modifier: Modifier,
    text: String,
    onTextChange: (String) -> Unit,
    kind: Int,
    onKindChange: (Int) -> Unit,
    placeholder: String,
    focusRequester: FocusRequester,
    saving: Boolean,
    importing: Boolean,
    lastDraftAt: Long,
    draft: Draft?,
    showDraftBanner: Boolean,
    onRestoreDraft: () -> Unit,
    onDismissDraft: () -> Unit,
    pendingImages: List<LocalImage>,
    onRemoveImage: (LocalImage) -> Unit,
    onPickImage: () -> Unit,
    onTakePhoto: () -> Unit,
    onPaste: () -> Unit,
    onSave: () -> Unit,
    onOpenFullScreen: () -> Unit,
    category: String?,
    onCategoryChange: (String?) -> Unit,
) {
    val palette = LocalShunji.current
    val density = LocalDensity.current
    val lineDp = with(density) { 30.sp.toDp() }
    val bodyStyle = TextStyle(
        color = palette.ink,
        fontFamily = WenKaiFontFamily,
        fontSize = 18.sp,
        lineHeight = 30.sp,
    )
    val textMeasurer = rememberTextMeasurer()
    var fieldWidthPx by remember { mutableStateOf(0) }
    val lineCount = remember(text, fieldWidthPx, lineDp) {
        if (text.isEmpty()) 0
        else if (fieldWidthPx <= 0) text.count { it == '\n' } + 1
        else textMeasurer.measure(
            text = AnnotatedString(text),
            style = bodyStyle,
            constraints = Constraints(maxWidth = fieldWidthPx),
        ).lineCount
    }
    val overflows = lineCount > 3
    val fieldHeight = lineDp * 3 + 8.dp
    val canSave = !saving && !importing && (text.isNotBlank() || pendingImages.isNotEmpty())

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(26.dp),
        color = palette.surface,
        border = BorderStroke(1.dp, palette.line.copy(alpha = 0.65f)),
        shadowElevation = 2.dp,
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Column(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(palette.paperDeep.copy(alpha = 0.72f))
                            .padding(3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        KindPill(
                            label = "文字",
                            selected = kind == NoteKind.TEXT.code,
                            onClick = { onKindChange(NoteKind.TEXT.code) },
                        )
                        KindPill(
                            label = "清单",
                            selected = kind == NoteKind.CHECKLIST.code,
                            onClick = { onKindChange(NoteKind.CHECKLIST.code) },
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    if (saving || importing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 1.6.dp,
                            color = palette.accent
                        )
                        Spacer(Modifier.width(10.dp))
                    }
                    if (text.isNotEmpty()) {
                        Text("${text.length} 字", color = palette.inkSoft, fontSize = 11.5.sp)
                        Spacer(Modifier.width(10.dp))
                    }
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickableNoRipple { if (canSave) onSave() },
                        shape = RoundedCornerShape(50),
                        color = if (canSave) palette.accent else palette.line,
                        shadowElevation = if (canSave) 1.5.dp else 0.dp,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 15.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ShunjiIcon(
                                R.drawable.ic_check,
                                null,
                                size = 15.dp,
                                tint = if (canSave) palette.paper else palette.inkSoft
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                "记下",
                                color = if (canSave) palette.paper else palette.inkSoft,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))
                CategorySelector(
                    selected = category,
                    onSelect = onCategoryChange,
                    hint = "可选",
                    compact = true,
                    modifier = Modifier
                        .padding(start = 2.dp)
                        .heightIn(min = 32.dp),
                )

                if (showDraftBanner && draft != null) {
                Spacer(Modifier.height(8.dp))
                    DraftBanner(
                        draft = draft,
                        onRestore = onRestoreDraft,
                        onDismiss = onDismissDraft,
                    )
                }

                Spacer(Modifier.height(6.dp))

                BasicTextField(
                    value = text,
                    onValueChange = onTextChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(fieldHeight)
                        .padding(horizontal = 2.dp)
                        .onSizeChanged { fieldWidthPx = it.width }
                        .focusRequester(focusRequester),
                    textStyle = bodyStyle,
                    cursorBrush = SolidColor(palette.accent),
                    maxLines = 3,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Default,
                    ),
                    decorationBox = { inner ->
                        Box {
                            if (text.isEmpty()) {
                                Text(
                                    placeholder,
                                    color = palette.inkSoft.copy(alpha = 0.65f),
                                    fontSize = 18.sp,
                                    fontFamily = WenKaiFontFamily,
                                    lineHeight = 30.sp,
                                )
                            }
                            inner()
                        }
                    },
                )

                if (pendingImages.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(60.dp)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        pendingImages.forEach { image ->
                            Box {
                                NoteThumb(
                                    path = image.path,
                                    modifier = Modifier
                                        .size(60.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                )
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .size(18.dp)
                                        .clip(CircleShape)
                                        .background(palette.ink.copy(alpha = 0.72f))
                                        .clickableNoRipple { onRemoveImage(image) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    ShunjiIcon(
                                        R.drawable.ic_close,
                                        "移除图片",
                                        size = 11.dp,
                                        tint = palette.paper
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(4.dp))
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    InputTool(R.drawable.ic_image, "相册", onPickImage)
                    InputTool(R.drawable.ic_camera, "拍照", onTakePhoto)
                    InputTool(R.drawable.ic_copy, "粘贴", onPaste)
                    if (overflows) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(palette.accentSoft)
                                .clickable { onOpenFullScreen() }
                                .padding(horizontal = 11.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ShunjiIcon(
                                R.drawable.ic_fullscreen,
                                "全屏输入",
                                size = 14.dp,
                                tint = palette.accent
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("全屏输入", color = palette.accent, fontSize = 12.sp)
                        }
                    }
                }
                if (!overflows && lastDraftAt > 0L) {
                    Spacer(Modifier.height(7.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(palette.sage)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            "草稿已存 ${TimeFmt.listTime(lastDraftAt)}",
                            color = palette.inkSoft.copy(alpha = 0.85f),
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                            maxLines = 2,
                            modifier = Modifier.weight(1f),
                        )
                    }
                } else if (!overflows && kind == NoteKind.CHECKLIST.code) {
                    Spacer(Modifier.height(7.dp))
                    Text(
                        "每行一条 · 保存后可勾选",
                        color = palette.inkSoft,
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun KindPill(label: String, selected: Boolean, onClick: () -> Unit) {
    val palette = LocalShunji.current
    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .clickableNoRipple(onClick),
        shape = RoundedCornerShape(50),
        color = if (selected) palette.ink else androidx.compose.ui.graphics.Color.Transparent,
        shadowElevation = if (selected) 1.dp else 0.dp,
    ) {
        Text(
            label,
            modifier = Modifier.padding(horizontal = 15.dp, vertical = 7.dp),
            color = if (selected) palette.paper else palette.inkSoft,
            fontSize = 12.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        )
    }
}

@Composable
private fun InputTool(icon: Int, label: String, onClick: () -> Unit) {
    val palette = LocalShunji.current
    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .clickableNoRipple(onClick),
        shape = RoundedCornerShape(50),
        color = palette.paperDeep.copy(alpha = 0.72f),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ShunjiIcon(icon, label, size = 16.dp, tint = palette.inkSoft)
            Spacer(Modifier.width(5.dp))
            Text(label, color = palette.inkSoft, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun DraftBanner(draft: Draft, onRestore: () -> Unit, onDismiss: () -> Unit) {
    val palette = LocalShunji.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(palette.accentSoft.copy(alpha = 0.75f))
            .padding(start = 11.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ShunjiIcon(R.drawable.ic_edit, null, size = 15.dp, tint = palette.accent)
        Spacer(Modifier.width(7.dp))
        Text(
            "未完成的草稿" +
                (draft.category?.let { " · $it" } ?: "") +
                " · ${TimeFmt.relative(draft.updatedAt)}" +
                (draft.source?.let { " · 来自 $it" } ?: ""),
            color = palette.ink,
            fontSize = 12.sp,
            maxLines = 1,
            modifier = Modifier.weight(1f)
        )
        Text(
            "恢复",
            color = palette.accent,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .clickableNoRipple(onRestore)
                .padding(horizontal = 6.dp, vertical = 3.dp)
        )
        Box(
            Modifier
                .size(22.dp)
                .clip(CircleShape)
                .clickableNoRipple(onDismiss),
            contentAlignment = Alignment.Center
        ) {
            ShunjiIcon(R.drawable.ic_close, "忽略草稿", size = 12.dp, tint = palette.inkSoft)
        }
    }
}

@Composable
private fun RecentArea(
    modifier: Modifier,
    notes: List<Note>,
    total: Int,
    hasMore: Boolean,
    homeLoaded: Boolean,
    selectedCategory: String?,
    onSelectCategory: (String?) -> Unit,
    loadingMore: Boolean,
    onLoadMore: () -> Unit,
    selecting: Boolean,
    selection: Set<Long>,
    highlightId: Long,
    listState: androidx.compose.foundation.lazy.LazyListState,
    onOpenDetail: (Long) -> Unit,
    onLongPress: (Long) -> Unit,
    onToggle: (Long) -> Unit,
    onDelete: (Long) -> Unit,
    onOpenHistory: () -> Unit,
) {
    val palette = LocalShunji.current
    Column(modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "最近记录",
                color = palette.ink,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.5.sp
            )
            Spacer(Modifier.width(9.dp))
            Surface(shape = RoundedCornerShape(50), color = palette.accentSoft) {
                Text(
                    if (total > 999) "999+" else total.toString(),
                    color = palette.accent,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                )
            }
            Spacer(Modifier.weight(1f))
            if (total > 0) {
                Text(
                    "查看全部",
                    color = palette.accent,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickableNoRipple(onOpenHistory)
                        .padding(horizontal = 9.dp, vertical = 6.dp)
                )
            }
        }

        CategoryFilterBar(
            selected = selectedCategory,
            onSelect = onSelectCategory,
            modifier = Modifier.padding(horizontal = 16.dp),
        )

        if (!homeLoaded && notes.isEmpty()) {
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(
                    modifier = Modifier.size(22.dp),
                    strokeWidth = 1.8.dp,
                    color = palette.accent
                )
            }
        } else if (total == 0 && notes.isEmpty()) {
            if (selectedCategory != null) {
                EmptyNotes(
                    title = "没有「$selectedCategory」标签的记录",
                    hint = "点上方「全部」查看所有记录，或换一个标签",
                    modifier = Modifier.weight(1f)
                )
            } else {
                EmptyNotes(
                    title = "还没有记录，写下第一条吧",
                    hint = "上面写一句，点「记下」就会出现在这里",
                    modifier = Modifier.weight(1f)
                )
            }
        } else {
            LaunchedEffect(listState, hasMore, notes.size, loadingMore) {
                if (!hasMore) return@LaunchedEffect
                snapshotFlow {
                    val last = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
                    last to listState.isScrollInProgress
                }.collect { (last, scrolling) ->
                    if (scrolling && last >= notes.size - 1 && !loadingMore) onLoadMore()
                }
            }
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp
                ),
                verticalArrangement = Arrangement.spacedBy(11.dp)
            ) {
                items(notes, key = { it.id }) { note ->
                    NoteRow(
                        note = note,
                        query = "",
                        selecting = selecting,
                        selected = note.id in selection,
                        highlighted = highlightId == note.id,
                        onClick = {
                            if (selecting) onToggle(note.id) else onOpenDetail(note.id)
                        },
                        onLongClick = { if (!selecting) onLongPress(note.id) },
                        onDelete = { onDelete(note.id) },
                        onCategoryClick = { category ->
                            onSelectCategory(if (selectedCategory == category) null else category)
                        },
                    )
                }
                if (hasMore) {
                    item(key = "load-more") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            TextButton(onClick = {
                                if (!loadingMore) {
                                    onLoadMore()
                                }
                            }) {
                                if (loadingMore) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(14.dp),
                                        strokeWidth = 1.5.dp,
                                        color = palette.accent
                                    )
                                    Spacer(Modifier.width(7.dp))
                                }
                                Text(
                                    if (loadingMore) "正在加载…" else "加载更多",
                                    color = palette.inkSoft,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    }
                } else if (total > 0) {
                    item(key = "list-end") {
                        ListFooter("共 $total 条 · 已全部加载")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun NoteRow(
    note: Note,
    query: String,
    selecting: Boolean,
    selected: Boolean,
    highlighted: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onDelete: () -> Unit,
    showSwipe: Boolean = true,
    onCategoryClick: ((String) -> Unit)? = null,
) {
    val palette = LocalShunji.current
    val background by animateColorAsState(
        targetValue = if (highlighted) palette.accentSoft else palette.surface,
        animationSpec = tween(600),
        label = "noteHighlight",
    )
    val content: @Composable () -> Unit = {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(onClick = onClick, onLongClick = onLongClick),
            shape = RoundedCornerShape(22.dp),
            color = background,
            border = BorderStroke(
                1.dp,
                if (selected) palette.accent.copy(alpha = 0.62f) else palette.line.copy(alpha = 0.7f),
            ),
            shadowElevation = if (selected || highlighted) 2.dp else 1.dp,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 17.dp, vertical = 15.dp),
                verticalAlignment = Alignment.Top
            ) {
                if (selecting) {
                    SelectionDot(selected = selected, modifier = Modifier.padding(top = 2.dp))
                    Spacer(Modifier.width(12.dp))
                } else {
                    Box(
                        Modifier
                            .padding(top = 10.dp)
                            .size(5.5.dp)
                            .clip(CircleShape)
                            .background(
                                if (note.pinned) palette.accent
                                else palette.line
                            )
                    )
                    Spacer(Modifier.width(12.dp))
                }
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        NoteBodyPreview(note, query, Modifier.weight(1f))
                        if (note.starred) {
                            Spacer(Modifier.width(6.dp))
                            ShunjiIcon(R.drawable.ic_star, "星标", size = 16.dp, tint = palette.accent)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (note.pinned) {
                            ShunjiIcon(R.drawable.ic_pin, "置顶", size = 13.dp, tint = palette.accent)
                            Spacer(Modifier.width(5.dp))
                        }
                        if (note.isChecklist) {
                            val (done, all) = Checklist.progress(note.content)
                            Text(
                                "$done/$all",
                                color = palette.sage,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Spacer(Modifier.width(8.dp))
                        }
                        NoteMetaRow(
                            note = note,
                            modifier = Modifier.weight(1f),
                            onCategoryClick = if (selecting) null else onCategoryClick,
                        )
                    }
                }
            }
        }
    }

    if (!selecting && showSwipe) {
        val dismissState = rememberSwipeToDismissBoxState(
            confirmValueChange = { value ->
                if (value == SwipeToDismissBoxValue.EndToStart) {
                    onDelete()
                    true
                } else false
            }
        )
        SwipeToDismissBox(
            state = dismissState,
            enableDismissFromStartToEnd = false,
            enableDismissFromEndToStart = true,
            backgroundContent = {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(22.dp))
                        .background(palette.accent.copy(alpha = 0.9f)),
                    contentAlignment = Alignment.CenterEnd
                ) {
                    Row(
                        modifier = Modifier.padding(end = 20.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ShunjiIcon(R.drawable.ic_delete, null, size = 19.dp, tint = palette.paper)
                        Spacer(Modifier.width(7.dp))
                        Text("删除", color = palette.paper, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
        ) {
            content()
        }
    } else {
        content()
    }
}
