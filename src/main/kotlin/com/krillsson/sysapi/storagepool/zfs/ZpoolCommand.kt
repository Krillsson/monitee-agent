package com.krillsson.sysapi.storagepool.zfs

import com.krillsson.sysapi.bash.Bash

/**
 * Read-only zpool calls. Both cover every imported pool, so no pool name is passed on.
 * -p exact numbers, -P full device paths, -L symlinks resolved so members read /dev/sdc1 like system.disks.
 */
class ZpoolCommand {
    companion object {
        private const val COMMAND = "zpool"
        val STATUS = listOf(COMMAND, "status", "-p", "-P", "-L")
        val LIST = listOf(COMMAND, "list", "-v", "-H", "-p", "-P", "-L", "-o", "name,size,alloc,free")
    }

    fun available(): Boolean = Bash.checkIfCommandExists(COMMAND).getOrNull() ?: false

    fun status(): String? = Bash.executeToText(STATUS).getOrNull()

    fun list(): String? = Bash.executeToText(LIST).getOrNull()
}
