package com.sztu.life.campuscard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CampusCardApiJsonTest {

    @Test
    fun parsesCodeQueueFromReplenishResponse() {
        val response = CampusCardApiJson.parse(
            """{"ret":true,"obj":{"codeVos":[{"code":"a"},{"code":"b"}]}}""",
        )
        assertTrue(response?.success == true)
        assertEquals(listOf("a", "b"), CampusCardApiJson.codes(response!!))
    }

    @Test
    fun parsesBalanceAndFullCodeScalars() {
        val balance = CampusCardApiJson.parse("""{"ret":true,"obj":12.34}""")
        assertEquals("12.34", CampusCardApiJson.scalar(balance!!))
        val fullCode = CampusCardApiJson.parse("""{"ret":true,"obj":"RFT://unit-test"}""")
        assertEquals("RFT://unit-test", CampusCardApiJson.scalar(fullCode!!))
    }

    @Test
    fun rejectsFailedAndMalformedEnvelopes() {
        val failed = CampusCardApiJson.parse("""{"ret":false,"msg":"登录已失效"}""")
        assertFalse(failed?.success == true)
        assertEquals("登录已失效", failed?.message)
        assertNull(CampusCardApiJson.parse("<html>login</html>"))
    }
}
