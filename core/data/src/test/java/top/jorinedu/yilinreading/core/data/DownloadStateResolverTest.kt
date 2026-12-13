package top.jorinedu.yilinreading.core.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadStateResolverTest {

    @Test
    fun `只有正在下载的书跳过判定`() {
        assertFalse(
            DownloadStateResolver.needsDetect(
                DownloadState.Downloading(done = 1, total = 10, bytesDone = 0, bytesTotal = 0),
            ),
        )
        assertTrue(DownloadStateResolver.needsDetect(DownloadState.Idle))
        assertTrue(DownloadStateResolver.needsDetect(DownloadState.Checking))
        assertTrue(DownloadStateResolver.needsDetect(DownloadState.Ready))
        assertTrue(DownloadStateResolver.needsDetect(DownloadState.Failed("x")))
    }

    @Test
    fun `判定真假都写回终态`() {
        assertEquals(DownloadState.Ready, DownloadStateResolver.detected(true))
        assertEquals(DownloadState.Idle, DownloadStateResolver.detected(false))
    }

    @Test
    fun `终态不会残留 Checking 中间态`() {
        assertTrue(DownloadStateResolver.detected(true) !is DownloadState.Checking)
        assertTrue(DownloadStateResolver.detected(false) !is DownloadState.Checking)
    }
}
