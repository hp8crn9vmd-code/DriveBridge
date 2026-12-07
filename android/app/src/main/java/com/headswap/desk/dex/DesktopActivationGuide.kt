package com.headswap.desk.dex

/** User-visible commands, with Android substitutions quoted for the host shell. */
internal object DesktopActivationGuide {
    const val PLATFORM_TOOLS_URL = "https://developer.android.com/tools/releases/platform-tools"
    fun command(windows: Boolean, audio: Boolean, screen: Boolean): String {
        val adb = if (windows) ".\\adb.exe" else "./adb"
        val flags = (if (audio) " --audio" else "") + (if (screen) " --screen" else "")
        return "$adb -d shell 'CLASSPATH=\$(pm path com.headswap.desk | cut -d: -f2 | head -n 1) app_process / com.headswap.desk.dex.ManualAccessLauncher$flags'"
    }
    fun instructions(audio: Boolean, screen: Boolean): String = """
        1. Install Android Platform Tools from Android Developers and open a terminal in the platform-tools directory.
        2. Enable USB debugging in the phone's Developer options. Connect the USB cable and authorize the computer on the phone.
        3. Verify the connection:

        Windows PowerShell:
        .\adb.exe devices

        macOS / Linux:
        ./adb devices

        4. Run one command for your operating system:

        Windows PowerShell:
        ${command(true, audio, screen)}

        macOS / Linux:
        ${command(false, audio, screen)}

        5. Wait for HEADSWAP_READY. Then connect the phone to CarLife.

        The command reflects the selected audio and panel control settings. Reactivate after a reboot or application update. Recovery of the independent display service on Android 17 may require Wi-Fi and wireless debugging.
    """.trimIndent()
}
