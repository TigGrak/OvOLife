package com.ovolife.app.ui.screen.about

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RepositoryInfoTest {
    @Test fun promptRequiresMoreThanThreeDaysBetweenOpensAndHonorsCooldown() {
        val first = StarUsage().visit(10)
        assertEquals(false, first.due(10))
        assertEquals(false, first.visit(13).due(13))
        assertEquals(false, (11L..20L).fold(first) { usage, day -> usage.visit(day) }.due(20))
        val returned = first.visit(14)
        assertEquals(true, returned.due(14))
        assertEquals(true, returned.visit(14).due(14))
        val snoozed = returned.snooze(14)
        assertEquals(false, snoozed.visit(20).due(20))
        assertEquals(true, snoozed.visit(21).due(21))
    }

    @Test fun readsStarsAndBranch() {
        val info = parseRepositoryInfo("""{"stargazers_count":0,"default_branch":"release/stable","watchers":9}""")
        assertEquals(0, info?.stars)
        assertEquals("$REPOSITORY/tree/release/stable", info?.sourceUrl)
    }

    @Test fun rejectsErrorResponses() {
        assertNull(parseRepositoryInfo("""{"message":"rate limited"}"""))
        assertNull(parseRepositoryInfo("oops"))
        assertNull(parseRepositoryInfo("""{"stargazers_count":-1,"default_branch":"main"}"""))
    }
}
