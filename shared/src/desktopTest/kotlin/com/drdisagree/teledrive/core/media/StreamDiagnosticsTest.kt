package com.drdisagree.teledrive.core.media

import com.drdisagree.teledrive.core.telegram.TelegramException
import java.io.IOException
import javax.crypto.AEADBadTagException
import org.junit.Assert.assertEquals
import org.junit.Test

class StreamDiagnosticsTest {
    @Test
    fun `classifies errors without copying private error text`() {
        assertEquals("TdStreamResolveFileRef", streamFailureTag(StreamStep.RESOLVE,
            TelegramException(400, "FILE_REFERENCE_EXPIRED private-file")))
        assertEquals("TdStreamReadIo", streamFailureTag(StreamStep.READ, IOException("private-path")))
        assertEquals("TdStreamDecryptAuthTag", streamFailureTag(StreamStep.DECRYPT,
            AEADBadTagException("private-key")))
        assertEquals("TdStreamRangeRateLimit", streamFailureTag(StreamStep.RANGE,
            TelegramException(429, "private-details")))
    }
}
