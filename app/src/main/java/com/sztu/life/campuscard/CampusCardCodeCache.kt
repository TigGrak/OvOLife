package com.sztu.life.campuscard

/** In-memory equivalent of the page's localStorage code queue for one two-hour cycle. */
class CampusCardCodeCache {
    private var cycleKey: String? = null
    private val codes = ArrayDeque<String>()

    @Synchronized
    fun pop(cycleKey: String): String? {
        resetIfCycleChanged(cycleKey)
        return codes.removeFirstOrNull()
    }

    @Synchronized
    fun add(cycleKey: String, values: List<String>) {
        resetIfCycleChanged(cycleKey)
        values.forEach { if (it.isNotBlank()) codes.addLast(it) }
    }

    @Synchronized
    fun clear() {
        cycleKey = null
        codes.clear()
    }

    private fun resetIfCycleChanged(cycleKey: String) {
        if (this.cycleKey != cycleKey) {
            this.cycleKey = cycleKey
            codes.clear()
        }
    }
}
