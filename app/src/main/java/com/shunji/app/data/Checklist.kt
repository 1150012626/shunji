package com.shunji.app.data

/**
 * 清单以纯文本保存，每行一条：
 * `[ ] 文本` / `[x] 文本`，行首空格代表缩进层级（每两个空格一层）。
 */
object Checklist {
    private val lineRegex = Regex("""^(\s*)\[( |x|X)]\s?(.*)$""")

    fun parse(content: String): List<CheckItem> {
        if (content.isBlank()) return emptyList()
        return content.lines()
            .filter { it.isNotBlank() }
            .map { line ->
                val m = lineRegex.find(line)
                if (m != null) {
                    val indentSpaces = m.groupValues[1].length
                    CheckItem(
                        indent = indentSpaces / 2,
                        done = m.groupValues[2].equals("x", ignoreCase = true),
                        text = m.groupValues[3],
                    )
                } else {
                    val leading = line.length - line.trimStart().length
                    CheckItem(indent = leading / 2, done = false, text = line.trim())
                }
            }
    }

    fun serialize(items: List<CheckItem>): String = items.joinToString("\n") { item ->
        val indent = "  ".repeat(item.indent.coerceIn(0, 8))
        val mark = if (item.done) "x" else " "
        "$indent[$mark] ${item.text}"
    }

    /** 速记页清单模式：把用户输入的普通行转成带勾选框的存储格式。 */
    fun fromPlainLines(text: String): String {
        val items = text.lines()
            .filter { it.isNotBlank() }
            .map { line ->
                val m = lineRegex.find(line)
                if (m != null) {
                    val leading = m.groupValues[1].length
                    CheckItem(
                        indent = leading / 2,
                        done = m.groupValues[2].equals("x", ignoreCase = true),
                        text = m.groupValues[3],
                    )
                } else {
                    val leading = line.length - line.trimStart().length
                    CheckItem(indent = leading / 2, done = false, text = line.trim())
                }
            }
        return serialize(items)
    }

    fun toggle(content: String, index: Int): String {
        val items = parse(content).toMutableList()
        if (index !in items.indices) return content
        val item = items[index]
        items[index] = item.copy(done = !item.done)
        return serialize(items)
    }

    fun setIndent(content: String, index: Int, indent: Int): String {
        val items = parse(content).toMutableList()
        if (index !in items.indices) return content
        items[index] = items[index].copy(indent = indent.coerceIn(0, 4))
        return serialize(items)
    }

    fun remove(content: String, index: Int): String {
        val items = parse(content).toMutableList()
        if (index in items.indices) items.removeAt(index)
        return serialize(items)
    }

    fun move(content: String, from: Int, to: Int): String {
        val items = parse(content).toMutableList()
        if (from !in items.indices || to !in items.indices || from == to) return content
        val item = items.removeAt(from)
        items.add(to, item)
        return serialize(items)
    }

    fun add(content: String, text: String, indent: Int = 0): String {
        val items = parse(content).toMutableList()
        items.add(CheckItem(indent = indent.coerceIn(0, 4), done = false, text = text))
        return serialize(items)
    }

    fun progress(content: String): Pair<Int, Int> {
        val items = parse(content)
        return items.count { it.done } to items.size
    }
}
