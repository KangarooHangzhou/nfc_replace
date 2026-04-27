package com.dabindev.nfc

import org.junit.Assert.assertTrue
import org.junit.Test

class NfcListLayoutPolicyTest {
    @Test
    fun usesSideBySidePanesOnPhonePortraitWidth() {
        assertTrue(NfcListLayoutPolicy.useSideBySidePanes(widthDp = 393))
    }
}
