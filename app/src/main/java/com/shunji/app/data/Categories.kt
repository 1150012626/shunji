package com.shunji.app.data

/** 本应用的固定标签集合。每条记录只属于一个标签。 */
object Categories {
    const val WORK = "工作"
    const val LIFE = "生活"
    const val THOUGHT = "感想"
    const val OTHER = "其他"

    val all = listOf(WORK, LIFE, THOUGHT, OTHER)

    fun normalize(value: String?): String? {
        val text = value?.trim().orEmpty()
        return all.firstOrNull { it == text }
    }

    /** 旧版 tags 列可能是空格分隔的自由标签；没有命中固定标签就视为未选择。 */
    fun fromStored(value: String?): String? {
        val raw = value.orEmpty().split(' ').map { it.trim() }.filter { it.isNotEmpty() }
        return raw.firstOrNull { it in all }
    }

    fun stored(value: String?): String {
        val normalized = normalize(value) ?: return " "
        return " $normalized "
    }
}
