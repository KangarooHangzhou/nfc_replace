package com.dabindev.nfc

object NfcListLayoutPolicy {
    fun useSideBySidePanes(widthDp: Int): Boolean {
        return widthDp > 0
    }
}
