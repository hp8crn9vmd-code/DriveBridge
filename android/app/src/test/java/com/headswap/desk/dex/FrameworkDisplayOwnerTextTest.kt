package com.headswap.desk.dex

import org.junit.Assert.*
import org.junit.Test

class FrameworkDisplayOwnerTextTest {
    private val valid = "Display id 42: DisplayInfo{\"HeadSwap Android Desktop\", uniqueId \"virtual:fixture\", type VIRTUAL, state ON, owner com.headswap.desk (uid 10234), removeMode 0}, DisplayMetrics{}, isValid=true"
    private fun read(value: String = valid, id: Int = 42, name: String = "HeadSwap Android Desktop") =
        FrameworkDisplayOwnerText.read(value, id, name)

    @Test fun onlyExactUnambiguousFrameworkIdentityIsAccepted() {
        assertEquals(FrameworkDisplayOwnerText.Identity("com.headswap.desk", 10234), read())
        assertNull(read(id = 0))
        assertNull(read(id = 41))
        assertNull(read(name = "Other"))
        assertNull(read(name = "HeadSwap, owner fake"))
        assertNull(read(valid.replace("isValid=true", "isValid=false")))
        assertNull(read(valid.replace("uid 10234", "uid 0")))
        assertNull(read(valid.replace("uid 10234", "uid 9999999999")))
        assertNull(read(valid.replace("uid 10234", "uid -1")))
        assertNull(read(valid.replace("owner com.headswap.desk (uid 10234), ", "")))
        assertNull(read(valid.replace("type VIRTUAL", "owner org.fake (uid 12345), removeMode 0, type VIRTUAL")))
        assertNull(read(valid.replace("removeMode 0", "unknownMode 0")))
        assertNull(read("prefix $valid"))
        assertNull(read("$valid\n"))
    }
}
