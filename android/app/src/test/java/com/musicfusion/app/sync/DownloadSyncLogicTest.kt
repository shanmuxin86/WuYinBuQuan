package com.musicfusion.app.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** fix266子项8 下载记录本地为准全量上行口径。 */
class DownloadSyncLogicTest {

    @Test
    fun `NAS镜像记录去前缀上行补齐服务器`() {
        // 服务器重建任务丢失：本机镜像记录上行同 id
        assertEquals("dl_1", DownloadSyncLogic
            .uploadRecordId("nas:dl_1", "nas", "done"))
        assertEquals("dl_2", DownloadSyncLogic
            .uploadRecordId("nas:dl_2", "mv", "done"))
        assertEquals("local1", DownloadSyncLogic
            .uploadRecordId("local1", "device", "done"))
    }

    @Test
    fun `他机镜像与已删除不上行`() {
        assertNull(DownloadSyncLogic
            .uploadRecordId("sync:dl_1", "device", "done"))
        assertNull(DownloadSyncLogic
            .uploadRecordId("nas:dl_1", "nas", "deleted"))
        assertNull(DownloadSyncLogic
            .uploadRecordId("local1", "device", "deleted"))
    }

    @Test
    fun `已知快照与上行同口径`() {
        assertEquals("dl_1", DownloadSyncLogic
            .knownRecordId("nas:dl_1", "nas"))
        assertEquals("dl_1", DownloadSyncLogic
            .knownRecordId("sync:dl_1", "device"))
        assertNull(DownloadSyncLogic
            .knownRecordId("sync:sync:dl_1", "device"))
    }

    @Test
    fun `下行回显不另落行撑大本机计数`() {
        val local = setOf("nas:dl_1", "local1", "sync:dl_9")
        assertTrue(DownloadSyncLogic
            .pullShouldSkip("dl_1", local))
        assertTrue(DownloadSyncLogic
            .pullShouldSkip("local1", local))
        assertTrue(DownloadSyncLogic
            .pullShouldSkip("dl_9", local))
        assertFalse(DownloadSyncLogic
            .pullShouldSkip("dl_3", local))
    }

    @Test
    fun `下行删除不删本地现存收藏`() {
        assertTrue(FavoriteSyncLogic
            .remoteDeletionKeepsLocal(localPresent = true))
        assertFalse(FavoriteSyncLogic
            .remoteDeletionKeepsLocal(localPresent = false))
    }
}
