package com.shunji.app.ui

import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shunji.app.R
import com.shunji.app.data.Categories
import com.shunji.app.data.Note
import com.shunji.app.data.NoteStore
import com.shunji.app.util.TimeFmt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId

private enum class TimeRange(val label: String) {
    ALL("全部"),
    TODAY("今天"),
    WEEK("近 7 天"),
    MONTH("近 30 天"),
}

private const val HISTORY_PAGE = 100
private const val SEARCH_LIMIT = 300

@Composable
fun HistoryScreen(
    store: NoteStore,
    active: Boolean,
    focusToken: Int,
    onBack: () -> Unit,
    onOpenDetail: (Long) -> Unit,
    onVisibleIds: (List<Long>) -> Unit,
    onPrefillNote: (String) -> Unit,
    onMessage: (String) -> Unit,
) {
    val palette = LocalShunji.current
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }
    val listState = rememberLazyListState()

    var query by rememberSaveable { mutableStateOf("") }
    var range by rememberSaveable { mutableStateOf(TimeRange.ALL) }
    var notes by remember { mutableStateOf<List<Note>>(emptyList()) }
    var allTotal by remember { mutableStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var loadingMore by remember { mutableStateOf(false) }

    val selecting by store.selecting.collectAsState()
    val selection by store.selection.collectAsState()
    val totalCount by store.total.collectAsState()
    val selectedCategory by store.categoryFilter.collectAsState()

    fun bounds(): Pair<Long, Long> {
        val now = System.currentTimeMillis()
        val zone = ZoneId.systemDefault()
        return when (range) {
            TimeRange.ALL -> 0L to Long.MAX_VALUE
            TimeRange.TODAY -> LocalDate.now().atStartOfDay(zone).toInstant().toEpochMilli() to Long.MAX_VALUE
            TimeRange.WEEK -> now - 7L * 24 * 3600 * 1000 to now
            TimeRange.MONTH -> now - 30L * 24 * 3600 * 1000 to now
        }
    }

    suspend fun reload() {
        loading = true
        try {
            val (from, to) = bounds()
            if (query.isBlank()) {
                allTotal = store.count(selectedCategory, from, to)
                notes = store.page(HISTORY_PAGE, 0, selectedCategory, from, to)
            } else {
                allTotal = store.searchCount(query, from, to, selectedCategory)
                notes = store.search(query, from, to, SEARCH_LIMIT, selectedCategory)
            }
        } finally {
            loading = false
        }
    }

    suspend fun loadMore() {
        if (query.isNotBlank() || loadingMore) return
        if (notes.size >= allTotal) return
        loadingMore = true
        try {
            val (from, to) = bounds()
            val next = store.page(HISTORY_PAGE, notes.size, selectedCategory, from, to)
            if (next.isEmpty()) {
                allTotal = notes.size
            } else {
                notes = (notes + next).distinctBy { it.id }
            }
        } finally {
            loadingMore = false
        }
    }

    LaunchedEffect(query, range, selectedCategory) {
        if (query.isNotBlank()) delay(200)
        reload()
    }

    LaunchedEffect(totalCount, active) {
        if (active && !selecting) reload()
    }

    LaunchedEffect(focusToken) {
        if (focusToken > 0) {
            delay(160)
            runCatching { focusRequester.requestFocus() }
            keyboard?.show()
        }
    }

    LaunchedEffect(active, notes) {
        if (active) onVisibleIds(notes.map { it.id })
    }

    LaunchedEffect(listState, notes.size, query, selectedCategory, allTotal) {
        if (query.isNotBlank()) return@LaunchedEffect
        snapshotFlow {
            val last = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            last to listState.isScrollInProgress
        }.collect { (last, scrolling) ->
            if (scrolling && last >= notes.size - 1 && notes.size < allTotal && !loadingMore) {
                loadMore()
            }
        }
    }

    BackHandler(enabled = active) {
        if (selecting) store.setSelecting(false) else onBack()
    }

    Column(Modifier.fillMaxSize().background(palette.paper)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .padding(start = 6.dp, end = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TopIconButton(R.drawable.ic_back, "返回速记", onBack)
            Spacer(Modifier.width(6.dp))
            Column {
                Text("历史记录", color = palette.ink, fontSize = 22.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp)
                Text(
                    when {
                        query.isBlank() && selectedCategory == null -> "共 $allTotal 条记录"
                        selectedCategory != null -> "$selectedCategory · $allTotal 条"
                        else -> "找到 $allTotal 条"
                    },
                    color = palette.inkSoft,
                    fontSize = 12.5.sp,
                )
            }
            Spacer(Modifier.weight(1f))
            TopIconButton(
                R.drawable.ic_select_all,
                "多选",
                onClick = {
                    keyboard?.hide()
                    store.setSelecting(true)
                },
            )
        }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 2.dp)
                .height(50.dp),
            shape = RoundedCornerShape(18.dp),
            color = palette.surface,
            border = androidx.compose.foundation.BorderStroke(1.dp, palette.line.copy(alpha = 0.75f)),
            shadowElevation = 1.dp,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 15.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ShunjiIcon(R.drawable.ic_search, null, size = 19.dp, tint = palette.accent)
                Spacer(Modifier.width(10.dp))
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(focusRequester),
                    textStyle = TextStyle(color = palette.ink, fontSize = 15.5.sp),
                    cursorBrush = SolidColor(palette.accent),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                    decorationBox = { inner ->
                        Box {
                            if (query.isEmpty()) {
                                Text(
                                    "搜索正文、标签或来源",
                                    color = palette.inkSoft.copy(alpha = 0.7f),
                                    fontSize = 14.5.sp
                                )
                            }
                            inner()
                        }
                    },
                )
                if (query.isNotEmpty()) {
                    Box(
                        Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .clickable { query = "" },
                        contentAlignment = Alignment.Center
                    ) {
                        ShunjiIcon(R.drawable.ic_close, "清空搜索", size = 15.dp, tint = palette.inkSoft)
                    }
                }
            }
        }

        CategoryFilterBar(
            selected = selectedCategory,
            onSelect = { category ->
                store.setCategoryFilter(category)
                scope.launch { runCatching { listState.animateScrollToItem(0) } }
            },
            modifier = Modifier
                .padding(horizontal = 18.dp, vertical = 10.dp),
        )

        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            item(key = "time-label") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ShunjiIcon(R.drawable.ic_clock, null, size = 14.dp, tint = palette.inkSoft.copy(alpha = 0.75f))
                    Spacer(Modifier.width(5.dp))
                    Text("时间", color = palette.inkSoft, fontSize = 12.5.sp)
                }
            }
            items(TimeRange.values().toList(), key = { it.name }) { item ->
                PillChoice(
                    text = item.label,
                    selected = range == item,
                    onClick = { range = item },
                )
            }
        }

        if (loading && notes.isEmpty()) {
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(
                    modifier = Modifier.size(24.dp),
                    strokeWidth = 2.dp,
                    color = palette.accent
                )
            }
        } else if (notes.isEmpty()) {
            HistoryEmpty(
                modifier = Modifier.weight(1f),
                query = query,
                category = selectedCategory,
                onCreate = {
                    if (query.isBlank()) onMessage("先输入要记录的内容")
                    else {
                        onPrefillNote(query)
                        onBack()
                    }
                }
            )
        } else {
            Box(Modifier.weight(1f)) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 4.dp, bottom = 34.dp),
                    verticalArrangement = Arrangement.spacedBy(11.dp)
                ) {
                    val groups = notes.groupBy { TimeFmt.dayKey(it.createdAt) }
                    groups.forEach { (key, groupNotes) ->
                        item(key = "day-$key") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 14.dp, bottom = 3.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    TimeFmt.dayHeader(groupNotes.first().createdAt),
                                    color = palette.ink,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 0.5.sp
                                )
                                Spacer(Modifier.width(8.dp))
                                Box(Modifier.weight(1f).height(1.dp).background(palette.line))
                                Spacer(Modifier.width(8.dp))
                                Text("${groupNotes.size} 条", color = palette.inkSoft, fontSize = 12.sp)
                            }
                        }
                        items(groupNotes, key = { it.id }) { note ->
                            NoteRow(
                                note = note,
                                query = query,
                                selecting = selecting,
                                selected = note.id in selection,
                                highlighted = false,
                                onClick = {
                                    if (selecting) store.toggleSelection(note.id)
                                    else onOpenDetail(note.id)
                                },
                                onLongClick = { if (!selecting) store.enterSelection(note.id) },
                                onDelete = {},
                                showSwipe = false,
                                onCategoryClick = { category ->
                                    store.toggleCategory(category)
                                    scope.launch {
                                        runCatching { listState.animateScrollToItem(0) }
                                    }
                                },
                            )
                        }
                    }
                    if (query.isBlank()) {
                        if (notes.size < allTotal) {
                            item(key = "history-more") {
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 12.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    TextButton(onClick = { scope.launch { loadMore() } }) {
                                        if (loadingMore) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(14.dp),
                                                strokeWidth = 1.5.dp,
                                                color = palette.accent
                                            )
                                            Spacer(Modifier.width(7.dp))
                                        }
                                        Text(
                                            if (loadingMore) "加载中…" else "加载更多",
                                            color = palette.inkSoft,
                                            fontSize = 13.sp
                                        )
                                    }
                                }
                            }
                        } else {
                            item(key = "history-end") {
                                ListFooter("已加载全部 $allTotal 条")
                            }
                        }
                    } else {
                        item(key = "history-hint") {
                            ListFooter(
                                if (notes.size >= SEARCH_LIMIT) "仅显示前 $SEARCH_LIMIT 条，继续输入可缩小范围"
                                else "共 ${notes.size} 条结果"
                            )
                        }
                    }
                }
                if (loading) {
                    CircularProgressIndicator(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 10.dp)
                            .size(16.dp),
                        strokeWidth = 1.6.dp,
                        color = palette.accent
                    )
                }
            }
        }
    }
}

@Composable
private fun HistoryEmpty(
    modifier: Modifier,
    query: String,
    category: String?,
    onCreate: () -> Unit,
) {
    val palette = LocalShunji.current
    val filtered = query.isNotBlank() || category != null
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        EmptyNotesIllustration()
        Spacer(Modifier.height(12.dp))
        Text(
            if (!filtered) "还没有任何记录" else "没有找到相关记录",
            color = palette.ink,
            fontSize = 19.sp,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(4.dp))
        Text(
            when {
                category != null && query.isNotBlank() -> "换一个关键词或标签，点「全部」清除标签筛选"
                category != null -> "换一个标签，或点「全部」查看所有记录"
                query.isNotBlank() -> "换个关键词，或把这段文字记下来"
                else -> "回到速记页写下第一条"
            },
            color = palette.inkSoft,
            fontSize = 14.sp,
            lineHeight = 22.sp,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        if (query.isNotBlank()) {
            Spacer(Modifier.height(16.dp))
            Surface(
                shape = RoundedCornerShape(50),
                color = palette.ink,
                modifier = Modifier.clip(RoundedCornerShape(50)).clickable(onClick = onCreate)
            ) {
                Text(
                    "以此为内容新建",
                    color = palette.paper,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 22.dp, vertical = 11.dp)
                )
            }
        }
    }
}
