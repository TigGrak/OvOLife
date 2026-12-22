package com.sztu.life.campuscard

import java.time.YearMonth
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class WalletParserTest {
    private val sample = """{"ret":true,"obj":{"income":0,"expenditure":-1.80,"totalPage":1,"total":1,
        "list":[{"idStr":"9900000000000000001","amount":-1.8,"itemName":"Shop","balance":0,
        "createTimeStr":"2026-12-09 12:27:10","tranOrder":"00001","outOrder":"PRO01","bankNameNo":"sensitive"}]}}"""
    private val month = WalletParser.page(sample)
    @Test fun serverRangeAndToken() {
        val shell = WalletParser.shell("""var strdata = '2025-09'; var enddata = '2026-12'
            $.post("/user/user/account/getAccountRecordList?from=&token=fake&yearMonth=" + res)""")
        assertEquals(YearMonth.of(2025,9), shell.first)
        assertEquals("fake", shell.token)
    }
    @Test fun keepsExactIdsSignsAndNoBankData() {
        val row = month.rows.single()
        assertEquals("9900000000000000001", row.id)
        assertEquals("-1.80", row.signed)
        assertEquals("1.80", month.expense)
        assertEquals("00001", row.serial)
        assertEquals("0.00", row.balance)
        assertFalse(Json.encodeToString(month).contains("sensitive"))
        assertEquals(month, Json.decodeFromString<WalletMonth>(Json.encodeToString(month)))
    }
    @Test fun emptyIsNotAnErrorButMalformedPagesAre() {
        assertTrue(WalletParser.page("""{"ret":true,"obj":{"totalPage":0,"list":[]}}""").rows.isEmpty())
        for (body in listOf("""{"ret":false}""","""{"ret":true,"obj":{"totalPage":2,"list":[]}}""","<html>Login</html>")) {
            assertTrue(runCatching { WalletParser.page(body) }.isFailure)
        }
    }
    @Test fun orderDetailUsesOfficialLabelsAndNestedSpans() {
        val details = WalletParser.details("""<div class="mui-row"><div class=" labeltitle">系统订单号</div>
             <div class="labelcon"><span>PRO01</span></div></div>
             <div><div class="labeltitle">支付方式</div><div class="labelcon">钱包</div></div>""")
        assertEquals(listOf("系统订单号" to "PRO01", "支付方式" to "钱包"), details)
    }
    @Test fun spliceOnlyOnContiguousOverlap() {
        val a = month.rows.first()
        val b = a.copy(id = "b")
        val c = a.copy(id = "c")
        val old = month.copy(total = 2, rows = listOf(a,b), checked = 100)
        val head = month.copy(total = 3, pages = 2, rows = listOf(c,a))
        assertEquals(listOf(c,a,b), mergeWalletHead(head, old, 500)?.rows)
        assertNull(mergeWalletHead(head.copy(rows = listOf(c,b)), old, 500))
        assertNull(mergeWalletHead(head, old, 90_000_000))
        assertNull(mergeWalletHead(head, old.copy(total = 9), 500))
    }
}
