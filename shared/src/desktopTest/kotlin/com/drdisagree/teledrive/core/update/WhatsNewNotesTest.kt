package com.drdisagree.teledrive.core.update

import org.junit.Assert.assertEquals
import org.junit.Test

class WhatsNewNotesTest {
    @Test fun showsOnlyChangesBeforeTechnicalDetails() {
        val notes = """
            ## What's new
            - Fixed backup percentage
            - Improved automatic backup

            ## Updating
            Install over the existing app.

            ## Verification
            APK SHA256
        """.trimIndent()
        assertEquals("- Fixed backup percentage\n- Improved automatic backup", whatsNewNotes(notes))
    }

    @Test fun usesBundledNotesWhenNoUpdateExists() {
        val installed = AppRelease("1.8.12", "- Always available", "")
        assertEquals(installed, selectWhatsNewRelease(null, null, installed))
    }

    @Test fun showsNewestNoticeOverPendingDownloadAndInstalledNotes() {
        val installed = AppRelease("1.8.12", "- Installed", "")
        val pending = AppRelease("1.8.13", "- Pending", "")
        val available = AppRelease("1.8.14", "- Latest", "")
        assertEquals(pending, selectWhatsNewRelease(null, pending, installed))
        assertEquals(available, selectWhatsNewRelease(available, pending, installed))
    }

    @Test fun acceptsSimpleReleaseNotes() {
        assertEquals("- Faster scans", whatsNewNotes("- Faster scans"))
        assertEquals("", whatsNewNotes("## Verification\nchecksum"))
    }
}
