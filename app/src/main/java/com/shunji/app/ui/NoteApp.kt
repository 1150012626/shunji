package com.shunji.app.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.shunji.app.R
import com.shunji.app.data.ExportResult
import com.shunji.app.data.NoteStore
import com.shunji.app.export.ShareUtil
import com.shunji.app.util.TimeFmt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.roundToInt

data class NotePrefill(val text: String, val token: Long)

private enum class ExportFormat { COPY, TXT, IMAGE }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoteApp(
    store: NoteStore,
    overlay: Boolean,
    share: SharePayload?,
    onShareConsumed: () -> Unit,
    onClose: () -> Unit,
) {
    val palette = LocalShunji.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by store.prefs.state.collectAsState()
    val selecting by store.selecting.collectAsState()
    val selection by store.selection.collectAsState()

    var screen by rememberSaveable { mutableStateOf("note") }
    var detailId by rememberSaveable { mutableStateOf(-1L) }
    var detailReturn by rememberSaveable { mutableStateOf("note") }
    var historyFocusToken by remember { mutableStateOf(0) }
    var prefill by remember { mutableStateOf<NotePrefill?>(null) }
    var visibleIds by remember { mutableStateOf<List<Long>>(emptyList()) }

    val snackbar = remember { SnackbarHostState() }
    var busy by remember { mutableStateOf<String?>(null) }
    var undoBatch by remember { mutableStateOf<com.shunji.app.data.DeletedBatch?>(null) }
    var exportResult by remember { mutableStateOf<ExportResult?>(null) }
    var showExportSheet by remember { mutableStateOf(false) }
    var exportIds by remember { mutableStateOf<List<Long>>(emptyList()) }
    var confirmDeleteIds by remember { mutableStateOf<List<Long>?>(null) }
    var showClearConfirm by remember { mutableStateOf(false) }
    var pendingExportAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var renameIds by remember { mutableStateOf<List<Long>?>(null) }
    var renameText by remember { mutableStateOf("") }

    val message: (String) -> Unit = { text ->
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(text)
        }
    }

    val legacyStoragePermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val action = pendingExportAction
        pendingExportAction = null
        if (granted && action != null) action()
        else if (!granted) message("未授予存储权限，导出将写入应用专属目录")
    }

    fun deleteNow(ids: List<Long>) {
        if (ids.isEmpty()) return
        val batch = store.delete(ids) ?: return
        undoBatch = batch
    }

    fun ordered(notes: List<com.shunji.app.data.Note>): List<com.shunji.app.data.Note> =
        notes.sortedWith(compareByDescending<com.shunji.app.data.Note> { it.pinned }
            .thenByDescending { it.createdAt })

    fun exportOrdered(notes: List<com.shunji.app.data.Note>): List<com.shunji.app.data.Note> =
        notes.sortedWith(compareBy<com.shunji.app.data.Note> { it.createdAt }.thenBy { it.id })

    fun exportNotes(ids: List<Long>, format: ExportFormat, customName: String? = null) {
        if (ids.isEmpty()) {
            message("还没有可导出的记录")
            return
        }
        if (format != ExportFormat.COPY && Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            pendingExportAction = { exportNotes(ids, format, customName) }
            legacyStoragePermission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            return
        }
        if (format == ExportFormat.TXT && customName == null) {
            renameIds = ids
            renameText = "瞬记_${TimeFmt.fileStampNow()}_${ids.size}"
            return
        }
        scope.launch {
            busy = if (format == ExportFormat.IMAGE) "正在生成长图…" else "正在整理记录…"
            try {
                val notes = exportOrdered(store.notesByIds(ids))
                if (notes.isEmpty()) {
                    message("记录已不存在")
                    return@launch
                }
                if (notes.size > 1000) {
                    message("已选内容过大，请分批导出")
                    return@launch
                }
                val bytes = notes.sumOf { note ->
                    note.content.toByteArray(Charsets.UTF_8).size.toLong() +
                        note.attachments.sumOf { att -> runCatching { File(att.path).length() }.getOrDefault(0L) }
                }
                if (bytes > 20L * 1024 * 1024) {
                    message("已选内容过大，请分批导出")
                    return@launch
                }
                when (format) {
                    ExportFormat.COPY -> {
                        ShareUtil.copy(context, ShareUtil.buildTimestampedText(notes))
                        message("已复制 ${notes.size} 条记录")
                    }

                    ExportFormat.TXT -> {
                        val result = store.exportText(notes, customName)
                        if (result == null) message("导出失败，请检查存储空间") else exportResult = result
                    }

                    ExportFormat.IMAGE -> {
                        val result = store.exportLongImage(notes)
                        if (result == null) message("长图生成失败") else exportResult = result
                    }
                }
            } catch (t: Throwable) {
                message("导出失败，请检查存储空间后重试")
            } finally {
                busy = null
            }
        }
    }

    LaunchedEffect(share?.token) {
        if (share != null) {
            screen = "note"
            detailId = -1
        }
    }

    LaunchedEffect(screen, detailId) {
        if (screen == "detail" && detailId <= 0) screen = "note"
    }

    LaunchedEffect(undoBatch) {
        val batch = undoBatch ?: return@LaunchedEffect
        delay(5000)
        if (undoBatch === batch) {
            store.finalizeDelete()
            undoBatch = null
        }
    }

    BackHandler(enabled = selecting && (screen == "note" || screen == "history")) {
        store.setSelecting(false)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.paper)
            .then(if (overlay) Modifier else Modifier.statusBarsPadding().navigationBarsPadding())
            .imePadding()
    ) {
        NoteScreen(
            store = store,
            overlay = overlay,
            active = screen == "note",
            share = share,
            onShareConsumed = onShareConsumed,
            prefill = prefill,
            onPrefillConsumed = { prefill = null },
            onClose = onClose,
            onOpenHistory = { focus ->
                historyFocusToken = if (focus) historyFocusToken + 1 else 0
                screen = "history"
            },
            onOpenSettings = { screen = "settings" },
            onOpenDetail = { id ->
                detailReturn = screen
                detailId = id
                screen = "detail"
            },
            onQuickDelete = { id -> deleteNow(listOf(id)) },
            onVisibleIds = { ids -> if (screen == "note") visibleIds = ids },
            onExportAll = {
                scope.launch {
                    val all = store.allNotes()
                    exportNotes(all.map { it.id }, ExportFormat.TXT)
                }
            },
            onRequestClearAll = { showClearConfirm = true },
            onMessage = message,
        )

        if (screen == "history" || (screen == "detail" && detailReturn == "history")) {
            HistoryScreen(
                store = store,
                active = screen == "history",
                focusToken = historyFocusToken,
                onBack = { screen = "note" },
                onOpenDetail = { id ->
                    detailReturn = "history"
                    detailId = id
                    screen = "detail"
                },
                onVisibleIds = { ids -> if (screen == "history") visibleIds = ids },
                onPrefillNote = { text ->
                    prefill = NotePrefill(text, System.nanoTime())
                    screen = "note"
                },
                onMessage = message,
            )
        }

        if (screen == "settings") {
            SettingsScreen(
                store = store,
                onBack = { screen = "note" },
                onExportAll = {
                    scope.launch {
                        val all = store.allNotes()
                        exportNotes(all.map { it.id }, ExportFormat.TXT)
                    }
                },
                onClearAll = { showClearConfirm = true },
                onMessage = message,
            )
        }

        if (screen == "detail" && detailId > 0) {
            DetailScreen(
                store = store,
                noteId = detailId,
                onBack = {
                    screen = detailReturn
                    detailId = -1
                },
                onDelete = { ids ->
                    screen = detailReturn
                    detailId = -1
                    deleteNow(ids)
                },
                onMessage = message,
            )
        }

        if (selecting && (screen == "note" || screen == "history")) {
            SelectionHeader(
                count = selection.size,
                visibleCount = visibleIds.size,
                onClose = { store.setSelecting(false) },
                onSelectAll = {
                    if (visibleIds.isEmpty()) message("当前没有可选记录")
                    else store.selectAll(visibleIds)
                },
                modifier = Modifier.align(Alignment.TopCenter),
            )
            SelectionActions(
                enabled = selection.isNotEmpty(),
                onCopy = {
                    scope.launch {
                        val notes = ordered(store.notesByIds(selection.toList()))
                        ShareUtil.copy(context, ShareUtil.buildPlainText(notes, settings.includeMetaOnCopy))
                        message("已复制 ${notes.size} 条记录")
                    }
                },
                onShare = {
                    scope.launch {
                        val notes = ordered(store.notesByIds(selection.toList()))
                        ShareUtil.shareText(context, ShareUtil.buildShareableSelection(notes))
                        store.setSelecting(false)
                    }
                },
                onStar = {
                    scope.launch {
                        val ids = selection.toList()
                        store.setStarred(ids, true)
                        message("已加星标")
                    }
                },
                onExport = {
                    exportIds = selection.toList()
                    if (exportIds.isEmpty()) message("请先选择记录") else showExportSheet = true
                },
                onDelete = {
                    if (selection.size > 500) message("单次最多删除 500 条，请分批处理")
                    else confirmDeleteIds = selection.toList()
                },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }

        undoBatch?.let { batch ->
            UndoBar(
                text = "已删除 ${batch.count} 条记录",
                onUndo = {
                    if (store.undoDelete(batch)) {
                        undoBatch = null
                        store.refresh()
                        message("已恢复 ${batch.count} 条记录")
                    } else {
                        undoBatch = null
                        message("撤销时间已过")
                    }
                },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            )
        }

        SnackbarHost(
            hostState = snackbar,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(
                    bottom = when {
                        selecting -> 86.dp
                        undoBatch != null -> 84.dp
                        else -> 16.dp
                    },
                    start = 16.dp,
                    end = 16.dp
                )
        ) { data ->
            Snackbar(
                snackbarData = data,
                containerColor = palette.ink,
                contentColor = palette.paper,
                actionColor = palette.accent,
                shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
            )
        }

        busy?.let { BusyDialog(it) }
    }

    if (showExportSheet) {
        ModalBottomSheet(
            onDismissRequest = { showExportSheet = false },
            containerColor = palette.surface,
            contentColor = palette.ink,
        ) {
            Column(Modifier.padding(start = 22.dp, end = 22.dp, bottom = 28.dp)) {
                Text("导出 ${exportIds.size} 条记录", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(7.dp))
                Text(
                    "文件写入「下载/瞬记」，可直接分享到微信、飞书或邮件。",
                    color = palette.inkSoft,
                    fontSize = 13.5.sp,
                    lineHeight = 21.sp
                )
                Spacer(Modifier.height(18.dp))
                ExportSheetRow(
                    icon = R.drawable.ic_copy,
                    title = "复制纯文本",
                    subtitle = "按时间先后合并，每条带时间戳",
                    onClick = {
                        showExportSheet = false
                        exportNotes(exportIds, ExportFormat.COPY)
                    }
                )
                ExportSheetRow(
                    icon = R.drawable.ic_file_text,
                    title = "导出 .txt",
                    subtitle = "每条带日期、时间与标签，UTF-8 编码",
                    onClick = {
                        showExportSheet = false
                        exportNotes(exportIds, ExportFormat.TXT)
                    }
                )
                ExportSheetRow(
                    icon = R.drawable.ic_image,
                    title = "导出长图",
                    subtitle = "宽 ${settings.longImageWidth}px，单张不超过 4000px",
                    onClick = {
                        showExportSheet = false
                        exportNotes(exportIds, ExportFormat.IMAGE)
                    }
                )
            }
        }
    }

    if (renameIds != null) {
        val ids = renameIds.orEmpty()
        AlertDialog(
            onDismissRequest = { renameIds = null },
            title = { Text("导出文件名") },
            text = {
                Column {
                    Text(
                        "将导出 ${ids.size} 条记录到「下载/瞬记」，可以修改文件名。",
                        color = palette.inkSoft,
                        fontSize = 13.5.sp,
                        lineHeight = 21.sp
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = renameText,
                        onValueChange = { renameText = it.take(60) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("文件名") },
                        suffix = { Text(".txt", fontSize = 13.sp) },
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val name = renameText.trim().ifBlank {
                        "瞬记_${TimeFmt.fileStampNow()}_${ids.size}"
                    }.removeSuffix(".txt")
                    renameIds = null
                    exportNotes(ids, ExportFormat.TXT, name)
                }) { Text("导出", color = palette.accent, fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = {
                TextButton(onClick = { renameIds = null }) {
                    Text("取消", color = palette.inkSoft)
                }
            },
            containerColor = palette.surface,
            titleContentColor = palette.ink,
        )
    }

    if (confirmDeleteIds != null) {
        val ids = confirmDeleteIds.orEmpty()
        AlertDialog(
            onDismissRequest = { confirmDeleteIds = null },
            title = { Text("删除 ${ids.size} 条记录？") },
            text = { Text("删除后 5 秒内可以撤销，超时后不写回收站。", color = palette.inkSoft, fontSize = 15.sp, lineHeight = 24.sp) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDeleteIds = null
                    deleteNow(ids)
                }) { Text("删除", color = palette.accent, fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteIds = null }) { Text("取消", color = palette.inkSoft) }
            },
            containerColor = palette.surface,
            titleContentColor = palette.ink,
            textContentColor = palette.inkSoft,
        )
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("清空全部数据？") },
            text = {
                Text(
                    "将删除全部记录、草稿与图片附件，无法恢复。建议先导出备份。",
                    color = palette.inkSoft,
                    fontSize = 15.sp,
                    lineHeight = 24.sp
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showClearConfirm = false
                    undoBatch = null
                    store.clearAll()
                    message("已清空全部记录")
                }) { Text("清空", color = palette.accent, fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) { Text("取消", color = palette.inkSoft) }
            },
            containerColor = palette.surface,
            titleContentColor = palette.ink,
            textContentColor = palette.inkSoft,
        )
    }

    if (exportResult != null) {
        val result = exportResult!!
        AlertDialog(
            onDismissRequest = { exportResult = null },
            title = { Text("导出完成") },
            text = {
                Column {
                    Text("已保存到「下载/瞬记」：", color = palette.inkSoft, fontSize = 14.5.sp)
                    Spacer(Modifier.height(10.dp))
                    result.names.take(6).forEach { name ->
                        Text("· $name", fontSize = 14.5.sp, lineHeight = 22.sp, color = palette.ink)
                    }
                    if (result.names.size > 6) {
                        Text("等 ${result.names.size} 个文件", color = palette.inkSoft, fontSize = 13.sp)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "导出时间 ${TimeFmt.detailTime(System.currentTimeMillis())}",
                        color = palette.inkSoft,
                        fontSize = 12.5.sp
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    ShareUtil.shareFiles(context, result)
                    exportResult = null
                }) { Text("分享", color = palette.accent, fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = {
                TextButton(onClick = { exportResult = null }) { Text("关闭", color = palette.inkSoft) }
            },
            containerColor = palette.surface,
            titleContentColor = palette.ink,
            textContentColor = palette.inkSoft,
        )
    }
}

@Composable
private fun SelectionHeader(
    count: Int,
    visibleCount: Int,
    onClose: () -> Unit,
    onSelectAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalShunji.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = palette.paper,
        shadowElevation = 3.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(62.dp)
                .padding(start = 6.dp, end = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TopIconButton(R.drawable.ic_close, "退出多选", onClose)
            Text(
                "已选 $count 条",
                color = palette.ink,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onSelectAll) {
                Text(
                    if (visibleCount > 0) "全选 $visibleCount" else "全选",
                    color = palette.accent,
                    fontSize = 14.5.sp
                )
            }
            TextButton(onClick = onClose) {
                Text("取消", color = palette.inkSoft, fontSize = 14.5.sp)
            }
        }
    }
}

@Composable
private fun SelectionActions(
    enabled: Boolean,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onStar: () -> Unit,
    onExport: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalShunji.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = palette.surface,
        shadowElevation = 14.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(74.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            SelectionAction(R.drawable.ic_copy, "复制", enabled, onCopy)
            SelectionAction(R.drawable.ic_share, "分享", enabled, onShare)
            SelectionAction(R.drawable.ic_star, "星标", enabled, onStar)
            SelectionAction(R.drawable.ic_download, "导出", enabled, onExport)
            SelectionAction(R.drawable.ic_delete, "删除", enabled, onDelete, danger = true)
        }
    }
}

@Composable
private fun SelectionAction(
    icon: Int,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    danger: Boolean = false,
) {
    val palette = LocalShunji.current
    val tint = when {
        !enabled -> palette.inkSoft.copy(alpha = 0.35f)
        danger -> palette.accent
        else -> palette.ink
    }
    Column(
        modifier = Modifier
            .width(64.dp)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 9.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        ShunjiIcon(icon, label, size = 24.dp, tint = tint)
        Spacer(Modifier.height(4.dp))
        Text(label, color = tint, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun ExportSheetRow(
    icon: Int,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    val palette = LocalShunji.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(44.dp)
                .height(44.dp)
                .background(palette.paperDeep, androidx.compose.foundation.shape.RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center
        ) {
            ShunjiIcon(icon, null, size = 22.dp, tint = palette.accent)
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = palette.ink)
            Spacer(Modifier.height(2.dp))
            Text(subtitle, fontSize = 13.sp, lineHeight = 20.sp, color = palette.inkSoft)
        }
        ShunjiIcon(R.drawable.ic_chevron, null, size = 18.dp, tint = palette.inkSoft)
    }
}
