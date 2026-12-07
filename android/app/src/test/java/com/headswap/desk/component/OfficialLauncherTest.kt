package com.headswap.desk.component

import org.junit.Assert.assertEquals
import org.junit.Test

class OfficialLauncherTest {
    @Test fun exactIdentityAndCapabilitiesRequired() {
        for (pkg in listOf(OfficialLauncher.PACKAGE, "other.launcher"))
            for (activity in listOf(OfficialLauncher.ACTIVITY, "other.Activity"))
                for (mode in listOf(OfficialLauncher.MODE, "other", null))
                    for (dashboard in listOf(false, true))
                        for (chrome in listOf(false, true))
                            assertEquals(pkg == OfficialLauncher.PACKAGE && activity == OfficialLauncher.ACTIVITY &&
                                mode == OfficialLauncher.MODE && dashboard && chrome,
                                OfficialLauncher.matches(pkg, activity, mode, dashboard, chrome))
    }
}
