package com.musicfusion.app.sync

/**
 * fix266子项8 下载记录同步口径（本地为准）：本机
 * 非 deleted 记录全量上行补齐服务器——含 NAS 镜像
 * 记录（id 去 nas: 前缀与服务器任务同 id，服务器
 * 计数按 id 并集去重；服务器重建任务丢失后靠本机
 * 记录补齐，不再本机 2 条服务器永远 1 条）；他机
 * sync: 镜像不上行防增殖。对比表本机数（非
 * deleted 全量）与上行集、服务器并集计数同一套。
 */
object DownloadSyncLogic {

    /** 本机行上行记录 id；不上行返回 null。 */
    fun uploadRecordId(
        id: String, target: String, status: String,
    ): String? {
        if (status == "deleted") return null
        if (id.startsWith("sync:")) return null
        if (id.startsWith("nas:") &&
            target in setOf("nas", "mv")) {
            return id.removePrefix("nas:")
                .takeIf { it.isNotBlank() }
        }
        return id
    }

    /** 已知快照/墓碑口径 id（与上行 id 同套）。 */
    fun knownRecordId(id: String, target: String): String? =
        when {
            id.startsWith("sync:sync:") -> null
            id.startsWith("sync:") ->
                id.removePrefix("sync:")
                    .takeIf { it.isNotBlank() }
            id.startsWith("nas:") &&
                target in setOf("nas", "mv") ->
                id.removePrefix("nas:")
                    .takeIf { it.isNotBlank() }
            else -> id
        }

    /**
     * 下行记录是否跳过：本机已有同 id 自有行、或
     * NAS 镜像行（nas:<id>）时不另落 sync: 行，
     * 防本机计数被下行回显撑大、与服务器不一致。
     */
    fun pullShouldSkip(
        remoteId: String, localIds: Set<String>,
    ): Boolean =
        remoteId in localIds ||
            "nas:$remoteId" in localIds ||
            "sync:$remoteId" in localIds
}
