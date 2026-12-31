package com.sztu.life.timetable.model

import java.math.BigDecimal
import java.math.MathContext

internal data class StudyProgress(
    val total: Credits?,
    val categories: List<Category>,
    val coverage: Coverage? = null,
) {
    data class Credits(
        val earned: BigDecimal?,
        val required: BigDecimal?,
        val inProgress: BigDecimal? = null,
        val remaining: BigDecimal? = null,
    ) {
        val fraction: Float?
            get() {
                val target = required?.takeIf { it.signum() > 0 } ?: return null
                return earned?.divide(target, MathContext.DECIMAL64)?.toFloat()?.coerceIn(0f, 1f)
            }
    }

    data class Coverage(val name: String, val earned: Int, val required: Int) {
        val fraction: Float? get() = if (required > 0) (earned.toFloat() / required).coerceIn(0f, 1f) else null
    }

    data class Requirement(val name: String, val credits: Credits)

    data class PendingItem(val name: String, val code: String, val credits: BigDecimal?)

    data class Category(
        val name: String,
        val requirements: List<Requirement>,
        val pending: List<PendingItem>,
    )
}
