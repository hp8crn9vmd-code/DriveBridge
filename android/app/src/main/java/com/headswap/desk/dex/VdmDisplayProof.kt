package com.headswap.desk.dex

/** Evidence policy shared by the gateway and the independent authenticated shell reader. */
internal object VdmDisplayProof {
    const val SHELL_UID = 2000
    private const val TRUSTED = 1 shl 7
    private const val ALWAYS_UNLOCKED = 1 shl 9
    private const val REQUIRED = TRUSTED or ALWAYS_UNLOCKED

    fun frameworkMatches(id: Int, group: Int, observedId: Int, observedGroup: Int,
                         owner: Int, flags: Int): Boolean =
        id > 0 && group > 0 && observedId == id && observedGroup == group &&
            owner == SHELL_UID && flags and REQUIRED == REQUIRED

    /** A concrete mismatch must never be replaced by a successful helper reply. */
    fun accepts(id: Int, group: Int, flags: Int, localGroup: Int?, localOwner: Int?,
                independentRead: () -> Boolean): Boolean {
        if (id <= 0 || group <= 0 || flags and REQUIRED != REQUIRED) return false
        if (localGroup != null && localGroup != group) return false
        if (localOwner != null && localOwner != SHELL_UID) return false
        if (localGroup != null && localOwner != null) return true
        return independentRead()
    }
}
