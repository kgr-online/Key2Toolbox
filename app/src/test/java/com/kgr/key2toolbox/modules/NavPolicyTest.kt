package com.kgr.key2toolbox.modules

import com.kgr.key2toolbox.modules.NavPolicy.Mode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NavPolicyTest {
    @Test fun beltShownTakesOverNavigation() {
        val s = NavPolicy.desired(beltOn = true, beltShown = true, mode = Mode.PHYSICAL)!!
        assertTrue(s.blocker); assertEquals(true, s.navbar); assertEquals(2, s.navMode); assertEquals(true, s.hintHidden)
    }

    @Test fun beltHiddenFreesKeysAndBarButKeepsGestures() {
        val s = NavPolicy.desired(beltOn = true, beltShown = false, mode = Mode.THREE_BUTTON)!!
        assertFalse(s.blocker); assertEquals(false, s.navbar); assertEquals(2, s.navMode); assertEquals(true, s.hintHidden)
    }

    @Test fun beltOffFollowsTheChosenMode() {
        assertNull(NavPolicy.desired(false, false, Mode.SYSTEM))
        val phys = NavPolicy.desired(false, false, Mode.PHYSICAL)!!
        assertFalse(phys.blocker); assertEquals(false, phys.navbar); assertEquals(0, phys.navMode)
        val ges = NavPolicy.desired(false, false, Mode.GESTURES)!!
        assertTrue(ges.blocker); assertEquals(2, ges.navMode)
        val three = NavPolicy.desired(false, false, Mode.THREE_BUTTON)!!
        assertTrue(three.blocker); assertEquals(true, three.navbar); assertEquals(0, three.navMode)
        assertNull(ges.hintHidden) // the hint is only ours to hide under the belt
    }

    @Test fun visibilityIsIgnoredWhenTheBeltIsOff() {
        for (m in Mode.entries) assertEquals(NavPolicy.desired(false, true, m), NavPolicy.desired(false, false, m))
    }

    @Test fun bootScriptOnlyWhereKeysStayBlocked() {
        assertTrue(NavPolicy.persistsBlocker(true, Mode.SYSTEM))
        assertTrue(NavPolicy.persistsBlocker(false, Mode.GESTURES))
        assertFalse(NavPolicy.persistsBlocker(false, Mode.PHYSICAL))
        assertFalse(NavPolicy.persistsBlocker(false, Mode.SYSTEM))
    }

    @Test fun unknownIdFallsBackToSystem() = assertEquals(Mode.SYSTEM, Mode.fromId(99))
}
