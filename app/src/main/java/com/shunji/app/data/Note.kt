package com.shunji.app.data

data class Note(
    val id: Long,
    val content: String,
    val category: String,
    val pinned: Boolean,
    val createdAt: Long,
    val updatedAt: Long
)

val NoteCategories = listOf("灵感", "待办", "生活", "工作")
