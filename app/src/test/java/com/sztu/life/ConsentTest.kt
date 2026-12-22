package com.sztu.life

import com.sztu.life.session.SessionKind
import org.junit.Assert.*
import org.junit.Test

class ConsentTest {
    @Test fun decliningIsLocalOnlyUntilTheRequestedServiceIsApproved() {
        val first = ConsentState()
        assertEquals(ConsentStep.TERMS, first.step)
        val local = first.answer(false)
        assertNull(local.step)
        SessionKind.entries.forEach { assertFalse(local.allows(it)) }
        val login = local.copy(pending = SessionKind.TIMETABLE)
        assertEquals(ConsentStep.TERMS, login.step)
        assertNull(login.answer(false).pending)
        val accepted = login.answer(true)
        assertEquals(SessionKind.TIMETABLE, accepted.pending)
        assertTrue(accepted.allows(SessionKind.TIMETABLE))
        assertFalse(accepted.allows(SessionKind.CAMPUS_CARD))
    }

    @Test fun cardConsentIsIndependentAndVersioned() {
        val login = ConsentState.declined().copy(pending = SessionKind.CAMPUS_CARD)
        val card = login.answer(true)
        assertEquals(ConsentStep.CARD, card.step)
        assertFalse(card.allows(SessionKind.CAMPUS_CARD))
        assertTrue(card.answer(false).allows(SessionKind.TIMETABLE))
        assertNull(card.answer(false).pending)
        val accepted = card.answer(true)
        assertTrue(accepted.allows(SessionKind.CAMPUS_CARD))
        assertEquals(SessionKind.CAMPUS_CARD, accepted.pending)
        assertNull(accepted.step)
        val expired = accepted.copy(decision = 99)
        assertEquals(ConsentStep.TERMS, expired.step)
        assertFalse(expired.allows(SessionKind.CAMPUS_CARD))
        assertFalse(expired.answer(true).card)
    }
}
