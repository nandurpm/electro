package com.electrokit.app.update

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Verifies which stable versions may produce an on-device alert. */
class UpdateNotificationPolicyTests {
    @Test
    fun alertOnlyOnceForNewOfficialVersions() {
        assertFalse(UpdatePolicy.shouldShowAlert("4.7.0", "4.7.0", null, false))
        assertFalse(UpdatePolicy.shouldShowAlert("4.7.0", "4.6.9", null, false))
        assertFalse(UpdatePolicy.shouldShowAlert("4.7.0", "5.0.0-beta", null, false))
        assertTrue(UpdatePolicy.shouldShowAlert("4.7.0", "5.0.0", null, false))
        assertFalse(UpdatePolicy.shouldShowAlert("4.7.0", "5.0.0", "5.0.0", false))
        assertTrue(UpdatePolicy.shouldShowAlert("4.7.0", "5.0.1", "5.0.0", false))
    }

    @Test
    fun laterSuppressesOptionalPatchButNotARequiredUpgrade() {
        assertFalse(UpdatePolicy.shouldShowAlert("4.7.0", "4.7.1", null, true))
        assertTrue(UpdatePolicy.shouldShowAlert("4.7.0", "4.8.0", null, true))
    }
}
