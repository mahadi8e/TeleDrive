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

    @Test fun acceptsSimpleReleaseNotes() {
        assertEquals("- Faster scans", whatsNewNotes("- Faster scans"))
        assertEquals("", whatsNewNotes("## Verification\nchecksum"))
    }
}
