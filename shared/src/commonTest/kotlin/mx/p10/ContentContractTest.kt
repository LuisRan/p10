package mx.p10

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ContentContractTest {
    @Test
    fun checksFormatWithoutAssumingResourceExists() {
        assertEquals("solar", ContentContract.parseQr(ContentContract.encodeQr("solar")))
        assertEquals("desconocido", ContentContract.parseQr("p10:v1:desconocido"))
        for (invalid in listOf("", "https://example.com", "p10:v2:solar", "p10:v1:../solar", "p10:v1:" + "a".repeat(33))) {
            assertNull(ContentContract.parseQr(invalid))
        }
    }
}
