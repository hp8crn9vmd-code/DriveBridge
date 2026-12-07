package com.headswap.desk.update

import org.junit.Assert.assertEquals
import org.junit.Test

class InstalledComponentPolicyTest {
    @Test fun publisherVersionAndUpgradeAreIndependent() {
        val minimum = 334L
        for (trusted in listOf(false, true)) {
            for (installed in listOf(null, 333L, 334L, 335L)) {
                for (target in listOf(333L, 334L, 335L, 336L)) {
                    val expected = when {
                        !trusted || target < minimum -> false
                        installed == null -> true
                        else -> target > installed
                    }
                    assertEquals("publisher=$trusted installed=$installed target=$target", expected,
                        InstalledComponentPolicy.canUpgrade(trusted, installed, target, minimum))
                }
                if (installed != null) {
                    assertEquals(trusted && installed >= minimum,
                        InstalledComponentPolicy.canUse(trusted, installed, minimum))
                }
            }
        }
    }
}
