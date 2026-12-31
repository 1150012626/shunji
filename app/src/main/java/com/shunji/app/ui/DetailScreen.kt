package com.shunji.app.ui

import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.shunji.app.R
import com.shunji.app.data.Attachment
import com.shunji.app.data.Categories
import com.shunji.app.data.CheckItem
import com.shunji.app.data.Checklist
import com.shunji.app.data.LocalImage
import com.shunji.app.data.Note
import com.shunji.app.data.NoteStore
import com.shunji.app.export.ShareUtil
import com.shunji.app.util.ImageStore
import com.shunji.app.util.TimeFmt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

@Composable
fun DetailScreen(
    store: NoteStore,
    noteId: Long,
    onBack: () -> Unit,
    onDelete: (List<Long>) -> Unit,
    onMessage: (String) -> Unit,
) {
    val palette = LocalShunji.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by store.prefs.state.collectAsState()
    val lifecycleOwner = LocalLifecycleOwner.current

    var note by remember { mutableStateOf<Note?>(null) }
    var content by remember(noteId) { mutableStateOf("") }
    var savedContent by remember { mutableStateOf<String?>(null) }
    var images by remember { mutableStateOf<List<Attachment>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var previewPath by remember { mutableStateOf<String?>(null) }
    var cameraFile by remember { mutableStateOf<File?>(null) }
    var dragIndex by remember { mutableStateOf(-1) }
    var dragOffset by remember { mutableStateOf(0f) }

    val latestContent by rememberUpdatedState(content)
    val latestNote by rememberUpdatedState(note)

    LaunchedEffect(noteId) {
        loading = true
        val loaded = store.note(noteId)
        note = loaded
        if (loaded != null) {
            content = loaded.content
            savedContent = loaded.content
            images = loaded.attachments
        }
        loading = false
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                val current = latestNote
                if (current != null) {
                    store.updateNoteContentBlocking(noteId, latestContent, current.kind)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(content) {
        val saved = savedContent ?: return@LaunchedEffect
        if (content == saved) return@LaunchedEffect
        delay(650)
        val current = note ?: return@LaunchedEffect
        saving = true
        runCatching {
            store.updateNoteContent(noteId, content, current.kind)
            savedContent = content
            note = current.copy(content = content, updatedAt = System.currentTimeMillis())
        }.onFailure { onMessage("保存失败，请重试") }
        saving = false
    }

    fun flushAndBack() {
        val current = note
        if (current != null && content != savedContent) {
            scope.launch {
                store.updateNoteContent(noteId, content, current.kind)
                savedContent = content
                onBack()
            }
        } else {
            onBack()
        }
    }

    fun addImages(uris: List<Uri>) {
        if (uris.isEmpty()) return
        scope.launch {
            importing = true
            val imported = withContext(Dispatchers.IO) {
                uris.mapNotNull { uri -> ImageStore.importUri(context, uri) }
            }
            if (imported.isNotEmpty()) {
                store.addImages(noteId, imported)
                images = store.note(noteId)?.attachments ?: images
            } else {
                onMessage("图片读取失败")
            }
            importing = false
        }
    }

    val imagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetMultipleContents()
    ) { uris ->
        if (uris.isNotEmpty()) addImages(uris)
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
                    store.addImages(noteId, listOf(imported))
                    images = store.note(noteId)?.attachments ?: images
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
            takePicture.launch(
                FileProvider.getUriForFile(context, "${context.packageName}.files", file)
            )
        } catch (t: Throwable) {
            onMessage("没有找到可用的相机")
        }
    }

    fun pasteImage() {
        val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val uri = runCatching {
            manager.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
        }.getOrNull()
        if (uri != null) addImages(listOf(uri)) else onMessage("剪贴板里没有图片")
    }

    BackHandler { flushAndBack() }

    Column(Modifier.fillMaxSize().background(palette.paper)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .padding(start = 6.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TopIconButton(R.drawable.ic_back, "返回", onClick = { flushAndBack() })
            Spacer(Modifier.width(8.dp))
            Column {
                Text(
                    "记录详情",
                    color = palette.ink,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.5.sp
                )
                Text(
                    if (note?.isChecklist == true) "待办清单" else "随手记",
                    color = palette.inkSoft,
                    fontSize = 12.5.sp
                )
            }
            Spacer(Modifier.weight(1f))
            if (saving || importing) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 1.6.dp,
                    color = palette.accent
                )
                Spacer(Modifier.width(8.dp))
            }
            TopIconButton(
                if (note?.starred == true) R.drawable.ic_star else R.drawable.ic_star_outline,
                "星标",
                onClick = {
                    val current = note ?: return@TopIconButton
                    scope.launch {
                        store.toggleStar(noteId, !current.starred)
                        note = current.copy(starred = !current.starred)
                    }
                },
                tint = if (note?.starred == true) palette.accent else palette.inkSoft,
            )
            Box {
                TopIconButton(R.drawable.ic_more, "更多", { showMoreMenu = true })
                DropdownMenu(
                    expanded = showMoreMenu,
                    onDismissRequest = { showMoreMenu = false },
                ) {
                    DropdownMenuItem(
                        text = { Text(if (note?.pinned == true) "取消置顶" else "置顶记录") },
                        leadingIcon = { ShunjiIcon(R.drawable.ic_pin, null, size = 18.dp) },
                        onClick = {
                            showMoreMenu = false
                            val current = note ?: return@DropdownMenuItem
                            scope.launch {
                                store.togglePin(noteId, !current.pinned)
                                note = current.copy(pinned = !current.pinned)
                            }
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("复制正文") },
                        leadingIcon = { ShunjiIcon(R.drawable.ic_copy, null, size = 18.dp) },
                        onClick = {
                            showMoreMenu = false
                            val current = note ?: return@DropdownMenuItem
                            ShareUtil.copy(
                                context,
                                ShareUtil.buildPlainText(listOf(current.copy(content = content, attachments = images)), settings.includeMetaOnCopy)
                            )
                            onMessage("已复制")
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("分享") },
                        leadingIcon = { ShunjiIcon(R.drawable.ic_share, null, size = 18.dp) },
                        onClick = {
                            showMoreMenu = false
                            val current = note ?: return@DropdownMenuItem
                            ShareUtil.shareNote(
                                context,
                                current.copy(content = content, attachments = images)
                            )
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("删除记录", color = palette.accent) },
                        leadingIcon = { ShunjiIcon(R.drawable.ic_delete, null, size = 18.dp, tint = palette.accent) },
                        onClick = {
                            showMoreMenu = false
                            showDeleteConfirm = true
                        },
                    )
                }
            }
        }

        if (loading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = palette.accent, strokeWidth = 2.dp)
            }
        } else if (note == null) {
            Column(
                Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text("这条记录已经不存在", color = palette.inkSoft, fontSize = 13.sp)
                Spacer(Modifier.height(10.dp))
                TextButton(onClick = onBack) { Text("返回", color = palette.accent) }
            }
        } else {
            val current = note!!
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 44.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        TimeFmt.detailTime(current.createdAt),
                        color = palette.inkSoft,
                        fontSize = 12.5.sp
                    )
                    current.source?.let { source ->
                        Spacer(Modifier.width(8.dp))
                        Box(Modifier.size(3.dp).clip(CircleShape).background(palette.inkSoft.copy(alpha = 0.6f)))
                        Spacer(Modifier.width(8.dp))
                        Text("来自 $source", color = palette.inkSoft, fontSize = 12.5.sp)
                    }
                    Spacer(Modifier.weight(1f))
                    if (current.isChecklist) {
                        val (done, all) = Checklist.progress(content)
                        Text("$done / $all", color = palette.accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                Spacer(Modifier.height(12.dp))
                CategorySelector(
                    selected = current.category,
                    onSelect = { next ->
                        if (next != current.category) {
                            note = current.copy(category = next, updatedAt = System.currentTimeMillis())
                            if (store.categoryFilter.value != null &&
                                store.categoryFilter.value != next
                            ) {
                                store.clearCategoryFilter()
                            }
                            store.updateNoteCategoryBlocking(noteId, next)
                        }
                    },
                    hint = null,
                    compact = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(14.dp))

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(26.dp),
                    color = palette.surface,
                    border = BorderStroke(1.dp, palette.line.copy(alpha = 0.68f)),
                    shadowElevation = 2.dp,
                ) {
                    if (current.isChecklist) {
                        ChecklistEditor(
                            content = content,
                            onContentChange = { content = it },
                            dragIndex = dragIndex,
                            dragOffset = dragOffset,
                            onDragStateChange = { index, offset ->
                                dragIndex = index
                                dragOffset = offset
                            },
                            onDragFinish = { index, target ->
                                if (index >= 0 && target >= 0 && index != target) {
                                    content = Checklist.move(content, index, target)
                                }
                                dragIndex = -1
                                dragOffset = 0f
                            },
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 13.dp),
                        )
                    } else {
                        BasicTextField(
                            value = content,
                            onValueChange = { content = it },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 220.dp)
                                .padding(20.dp),
                            textStyle = TextStyle(
                                color = palette.ink,
                                fontFamily = WenKaiFontFamily,
                                fontSize = 18.sp,
                                lineHeight = 32.sp,
                            ),
                            cursorBrush = SolidColor(palette.accent),
                            decorationBox = { inner ->
                                Box {
                                    if (content.isEmpty()) {
                                        Text(
                                            "写点什么…",
                                            color = palette.inkSoft.copy(alpha = 0.62f),
                                            fontFamily = WenKaiFontFamily,
                                            fontSize = 18.sp
                                        )
                                    }
                                    inner()
                                }
                            },
                        )
                    }
                }

                if (images.isNotEmpty()) {
                    Spacer(Modifier.height(20.dp))
                    Text(
                        "图片 · ${images.size}",
                        color = palette.inkSoft,
                        fontSize = 13.sp,
                        letterSpacing = 0.8.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    Spacer(Modifier.height(9.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        images.forEach { attachment ->
                            Box {
                                NoteThumb(
                                    path = attachment.path,
                                    modifier = Modifier
                                        .size(96.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .clickable { previewPath = attachment.path }
                                )
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(5.dp)
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(palette.ink.copy(alpha = 0.80f))
                                        .clickable {
                                            scope.launch {
                                                store.removeAttachment(attachment.id, attachment.path)
                                                images = images.filterNot { it.id == attachment.id }
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    ShunjiIcon(R.drawable.ic_close, "移除图片", size = 13.dp, tint = palette.paper)
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ImageTool(R.drawable.ic_image, "添加图片") {
                        runCatching { imagePicker.launch("image/*") }
                            .onFailure { onMessage("没有找到可用的相册") }
                    }
                    ImageTool(R.drawable.ic_camera, "拍照") { takePhoto() }
                    ImageTool(R.drawable.ic_copy, "粘贴图片") { pasteImage() }
                }

                Spacer(Modifier.height(26.dp))
                Box(Modifier.fillMaxWidth().height(1.dp).background(palette.line.copy(alpha = 0.72f)))
                Spacer(Modifier.height(14.dp))
                Text(
                    "创建于 ${TimeFmt.detailTime(current.createdAt)}\n更新于 ${TimeFmt.detailTime(current.updatedAt)}",
                    color = palette.inkSoft.copy(alpha = 0.82f),
                    fontSize = 12.5.sp,
                    lineHeight = 20.sp,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    if (current.isChecklist) "长按条目左侧的把手可拖动排序；标签可在上方切换。"
                    else "标签可在上方切换；图片可点缩略图预览。",
                    color = palette.inkSoft.copy(alpha = 0.68f),
                    fontSize = 12.5.sp,
                    lineHeight = 20.sp,
                )
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("删除这条记录？") },
            text = { Text("删除后 5 秒内可以在列表页撤销。", color = palette.inkSoft, fontSize = 15.sp, lineHeight = 24.sp) },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteConfirm = false
                    note?.let { store.updateNoteContentBlocking(noteId, content, it.kind) }
                    onDelete(listOf(noteId))
                }) { Text("删除", color = palette.accent, fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("取消", color = palette.inkSoft)
                }
            },
            containerColor = palette.surface,
            titleContentColor = palette.ink,
        )
    }

    previewPath?.let { path ->
        Dialog(
            onDismissRequest = { previewPath = null },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.92f))
                    .clickable { previewPath = null },
                contentAlignment = Alignment.Center
            ) {
                val bitmap = rememberNoteBitmap(path, maxEdge = 1800)
                if (bitmap != null) {
                    androidx.compose.foundation.Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = "图片预览",
                        modifier = Modifier.fillMaxWidth(),
                        contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                    )
                } else {
                    Text("图片已丢失", color = Color.White)
                }
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 40.dp, end = 20.dp)
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center
                ) {
                    ShunjiIcon(R.drawable.ic_close, "关闭预览", size = 18.dp, tint = Color.White)
                }
            }
        }
    }
}

@Composable
private fun ImageTool(icon: Int, label: String, onClick: () -> Unit) {
    val palette = LocalShunji.current
    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(50),
        color = palette.paperDeep.copy(alpha = 0.72f),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ShunjiIcon(icon, label, size = 17.dp, tint = palette.inkSoft)
            Spacer(Modifier.width(5.dp))
            Text(label, color = palette.inkSoft, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun ChecklistEditor(
    content: String,
    onContentChange: (String) -> Unit,
    dragIndex: Int,
    dragOffset: Float,
    onDragStateChange: (Int, Float) -> Unit,
    onDragFinish: (Int, Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalShunji.current
    val density = LocalDensity.current
    val items = remember(content) { Checklist.parse(content) }
    val rowHeightPx = with(density) { 58.dp.toPx() }
    var newItem by remember { mutableStateOf("") }

    fun update(newItems: List<CheckItem>) {
        onContentChange(Checklist.serialize(newItems))
    }

    Column(modifier) {
        items.forEachIndexed { index, item ->
            var menuOpen by remember { mutableStateOf(false) }
            val dragging = dragIndex == index
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp)
                    .graphicsLayer {
                        translationY = if (dragging) dragOffset else 0f
                        shadowElevation = if (dragging) 8f else 0f
                    }
                    .background(
                        when {
                            dragging -> palette.surface
                            item.done -> palette.accentSoft.copy(alpha = 0.38f)
                            else -> Color.Transparent
                        },
                        RoundedCornerShape(13.dp)
                    )
                    .padding(horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .pointerInput(items, index) {
                            var dragTotal = 0f
                            detectDragGesturesAfterLongPress(
                                onDragStart = {
                                    dragTotal = 0f
                                    onDragStateChange(index, 0f)
                                },
                                onDrag = { change, amount ->
                                    change.consume()
                                    dragTotal += amount.y
                                    onDragStateChange(index, dragTotal)
                                },
                                onDragEnd = {
                                    val target = (index + (dragTotal / rowHeightPx).roundToInt())
                                        .coerceIn(0, items.lastIndex)
                                    onDragFinish(index, target)
                                },
                                onDragCancel = { onDragFinish(index, index) },
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    ShunjiIcon(R.drawable.ic_drag, "拖动排序", size = 18.dp, tint = palette.inkSoft.copy(alpha = 0.55f))
                }
                if (item.indent > 0) {
                    Spacer(Modifier.width((item.indent * 14).dp))
                }
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(if (item.done) palette.accent else palette.paperDeep)
                        .then(
                            if (!item.done) Modifier.border(
                                1.dp,
                                palette.inkSoft.copy(alpha = 0.45f),
                                CircleShape
                            ) else Modifier
                        )
                        .clickable {
                            update(items.toMutableList().also {
                                it[index] = item.copy(done = !item.done)
                            })
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (item.done) {
                        ShunjiIcon(R.drawable.ic_check, "已完成", size = 14.dp, tint = palette.paper)
                    }
                }
                Spacer(Modifier.width(8.dp))
                BasicTextField(
                    value = item.text,
                    onValueChange = { newText ->
                        val list = items.toMutableList()
                        list[index] = item.copy(text = newText)
                        update(list)
                    },
                    modifier = Modifier.weight(1f),
                    textStyle = TextStyle(
                        color = if (item.done) palette.inkSoft else palette.ink,
                        fontFamily = WenKaiFontFamily,
                        fontSize = 16.sp,
                        lineHeight = 24.sp,
                        textDecoration = if (item.done)
                            androidx.compose.ui.text.style.TextDecoration.LineThrough
                        else null,
                    ),
                    cursorBrush = SolidColor(palette.accent),
                    singleLine = true,
                )
                Box {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .clickable { menuOpen = true },
                        contentAlignment = Alignment.Center
                    ) {
                        ShunjiIcon(R.drawable.ic_more, "条目操作", size = 17.dp, tint = palette.inkSoft)
                    }
                    DropdownMenu(
                        expanded = menuOpen,
                        onDismissRequest = { menuOpen = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text("缩进子项") },
                            onClick = {
                                menuOpen = false
                                val list = items.toMutableList()
                                list[index] = item.copy(indent = (item.indent + 1).coerceAtMost(4))
                                update(list)
                            },
                        )
                        if (item.indent > 0) {
                            DropdownMenuItem(
                                text = { Text("取消缩进") },
                                onClick = {
                                    menuOpen = false
                                    val list = items.toMutableList()
                                    list[index] = item.copy(indent = item.indent - 1)
                                    update(list)
                                },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("上移") },
                            enabled = index > 0,
                            onClick = {
                                menuOpen = false
                                update(items.toMutableList().also {
                                    val moved = it.removeAt(index)
                                    it.add(index - 1, moved)
                                })
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("下移") },
                            enabled = index < items.lastIndex,
                            onClick = {
                                menuOpen = false
                                update(items.toMutableList().also {
                                    val moved = it.removeAt(index)
                                    it.add(index + 1, moved)
                                })
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("删除条目", color = palette.accent) },
                            onClick = {
                                menuOpen = false
                                update(items.filterIndexed { i, _ -> i != index })
                            },
                        )
                    }
                }
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 36.dp)
                    .height(1.dp)
                    .background(palette.line.copy(alpha = 0.55f))
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp),
                contentAlignment = Alignment.Center
            ) {
                ShunjiIcon(R.drawable.ic_add, null, size = 19.dp, tint = palette.accent)
            }
            BasicTextField(
                value = newItem,
                onValueChange = { newItem = it },
                modifier = Modifier.weight(1f),
                textStyle = TextStyle(color = palette.ink, fontFamily = WenKaiFontFamily, fontSize = 16.sp, lineHeight = 24.sp),
                cursorBrush = SolidColor(palette.accent),
                singleLine = true,
                decorationBox = { inner ->
                    Box {
                        if (newItem.isEmpty()) {
                            Text("添加一项…", color = palette.inkSoft.copy(alpha = 0.6f), fontFamily = WenKaiFontFamily, fontSize = 16.sp)
                        }
                        inner()
                    }
                },
            )
            TextButton(
                onClick = {
                    if (newItem.isNotBlank()) {
                        update(items + CheckItem(0, false, newItem.trim()))
                        newItem = ""
                    }
                }
            ) {
                Text("添加", color = palette.accent, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}
