package com.shunji.app.util

/**
 * 清单行使用 Markdown 风格的 "- [ ] " / "- [x] " 前缀，保存在普通笔记正文中。
 * 此文件只含纯 Kotlin 逻辑，方便在 JVM 单元测试中直接验证。
 */
data class ChecklistLine(
    val text: String,
    val checked: Boolean,
    val isChecklist: Boolean,
    val lineIndex: Int
)

private val uncheckedRegex = Regex("^\\s*- \\[ \\] ?(.*)$")
private val checkedRegex = Regex("^\\s*- \\[[xX]\\] ?(.*)$")

fun parseChecklist(content: String): List<ChecklistLine> =
    content.split("\n").mapIndexed { index, line ->
        val unchecked = uncheckedRegex.matchEntire(line)
        val checked = checkedRegex.matchEntire(line)
        when {
            unchecked != null -> ChecklistLine(
                text = unchecked.groupValues[1],
                checked = false,
                isChecklist = true,
                lineIndex = index
            )
            checked != null -> ChecklistLine(
                text = checked.groupValues[1],
                checked = true,
                isChecklist = true,
                lineIndex = index
            )
            else -> ChecklistLine(
                text = line,
                checked = false,
                isChecklist = false,
                lineIndex = index
            )
        }
    }

fun hasChecklist(content: String): Boolean = parseChecklist(content).any { it.isChecklist }

/** 返回切换指定行勾选状态后的完整正文；非清单行保持不变。 */
fun toggleChecklistLine(content: String, lineIndex: Int): String {
    val lines = content.split("\n").toMutableList()
    if (lineIndex !in lines.indices) return content
    val line = lines[lineIndex]
    val leading = line.takeWhile { it == ' ' || it == '\t' }
    val body = line.substring(leading.length)
    val toggled = when {
        body.startsWith("- [ ]") -> leading + "- [x]" + body.substring(5)
        body.startsWith("- [x]") || body.startsWith("- [X]") -> leading + "- [ ]" + body.substring(5)
        else -> return content
    }
    lines[lineIndex] = toggled
    return lines.joinToString("\n")
}

/** 编辑器里的“转成清单”：给每个非空、尚未成为清单项的行加上未勾选前缀。 */
fun toChecklistDraft(content: String): String =
    content.split("\n").joinToString("\n") { line ->
        val trimmed = line.trimStart()
        val leading = line.substring(0, line.length - trimmed.length)
        when {
            trimmed.isBlank() -> line
            trimmed.startsWith("- [ ]") || trimmed.startsWith("- [x]") || trimmed.startsWith("- [X]") -> line
            else -> leading + "- [ ] " + trimmed
        }
    }
