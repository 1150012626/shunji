package com.shunji.app.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChecklistTest {

    @Test
    fun parsesChecklistAndPlainLines() {
        val lines = parseChecklist("标题\n- [ ] 牛奶\n- [x] 面包\n- [X] 鸡蛋\n普通一行")

        assertEquals(5, lines.size)
        assertFalse(lines[0].isChecklist)
        assertEquals("标题", lines[0].text)

        assertTrue(lines[1].isChecklist)
        assertFalse(lines[1].checked)
        assertEquals("牛奶", lines[1].text)

        assertTrue(lines[2].isChecklist)
        assertTrue(lines[2].checked)
        assertEquals("面包", lines[2].text)

        assertTrue(lines[3].checked)
        assertEquals("鸡蛋", lines[3].text)

        assertFalse(lines[4].isChecklist)
        assertEquals("普通一行", lines[4].text)
        assertTrue(hasChecklist("- [ ] 任意一项"))
        assertFalse(hasChecklist("只有普通正文"))
    }

    @Test
    fun togglePreservesIndentAndLineStructure() {
        val original = "  - [ ] 子任务\n- [X] 已完成\n- 普通列表"

        val toggled = toggleChecklistLine(original, 0)
        assertEquals("  - [x] 子任务\n- [X] 已完成\n- 普通列表", toggled)

        val toggledBack = toggleChecklistLine(toggled, 1)
        assertEquals("  - [x] 子任务\n- [ ] 已完成\n- 普通列表", toggledBack)

        // 非清单行与原内容保持不变
        assertEquals(toggledBack, toggleChecklistLine(toggledBack, 2))
        assertEquals(toggledBack, toggleChecklistLine(toggledBack, 99))
    }

    @Test
    fun convertsDraftToChecklistWithoutDuplicatingMarkers() {
        val draft = "苹果\n  - [ ] 香蕉\n- [x] 橘子\n\n"
        val converted = toChecklistDraft(draft)
        assertEquals("- [ ] 苹果\n  - [ ] 香蕉\n- [x] 橘子\n\n", converted)
    }
}
