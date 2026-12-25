package com.musicfusion.app.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** fix118 下载目录显示名解析。 */
class DownloadDirLogicTest {
    @Test
    fun primaryTreeLabel() {
        assertEquals(
            "内部存储/Music/五音",
            DownloadDirLogic.labelOfTreeUri(
                "content://com.android.externalstorage.documents" +
                    "/tree/primary%3AMusic%2F%E4%BA%94%E9%9F%B3"),
        )
    }

    @Test
    fun primaryRootLabel() {
        assertEquals(
            "内部存储",
            DownloadDirLogic.labelOfTreeUri(
                "content://com.android.externalstorage.documents" +
                    "/tree/primary%3A"),
        )
    }

    @Test
    fun sdCardTreeLabel() {
        assertEquals(
            "1234-ABCD/Music",
            DownloadDirLogic.labelOfTreeUri(
                "content://com.android.externalstorage.documents" +
                    "/tree/1234-ABCD%3AMusic"),
        )
    }

    @Test
    fun invalidReturnsNull() {
        assertNull(DownloadDirLogic.labelOfTreeUri(null))
        assertNull(DownloadDirLogic.labelOfTreeUri(""))
        assertNull(DownloadDirLogic.labelOfTreeUri("content://x/y"))
    }

    @Test
    fun defaultLabelWhenUnset() {
        assertEquals(
            DownloadDirSettings.DEFAULT_LABEL,
            DownloadDirSettings().displayLabel,
        )
    }
}
