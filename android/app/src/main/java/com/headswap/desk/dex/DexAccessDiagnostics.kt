package com.headswap.desk.dex

import java.io.EOFException
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.nio.channels.InterruptedByTimeoutException
import java.util.Locale
import javax.net.ssl.SSLException
import javax.net.ssl.SSLHandshakeException
import javax.net.ssl.SSLProtocolException

enum class DexAccessStage {
    VALIDATE, IDENTITY, PAIR_CONNECT, PAIR_HANDSHAKE, PROBE_CONNECT, PROBE_SHELL, CONNECT
}

enum class DexAccessReason {
    INVALID_HOST, INVALID_PORT, INVALID_CODE, REFUSED, TIMEOUT, NETWORK_UNREACHABLE,
    PERMISSION_DENIED, TLS_HANDSHAKE, TLS_PROTOCOL, TLS_PROVIDER, PAIR_REJECTED,
    CONNECTION_CLOSED, IDENTITY_FAILURE, SHELL_REJECTED, IO_FAILURE, INTERNAL,
    AUTHORIZATION_REJECTED, TLS_VERSION_UNSUPPORTED, LOCAL_ADB_CONFIGURATION, LOCAL_ADB_RESTORE_REQUIRED,
    USB_DEBUGGING_DISABLED, ACTIVATION_BUILD_INCOMPATIBLE, INSTALLATION_PROOF_REJECTED
}

/** Deliberately omits the raw cause: library errors can carry pairing material. */
class DexAccessException(val stage: DexAccessStage, val reason: DexAccessReason) : IOException(
    "${DexAccessDiagnostics.stageLabel(stage)}: ${DexAccessDiagnostics.reasonLabel(reason, stage)} [$stage/$reason]"
)

internal object DexAccessDiagnostics {
    fun stageLabel(stage: DexAccessStage): String = when (stage) {
        DexAccessStage.VALIDATE -> "Parameter validation"
        DexAccessStage.IDENTITY -> "Saved ADB key"
        DexAccessStage.PAIR_CONNECT -> "Connecting to pairing port"
        DexAccessStage.PAIR_HANDSHAKE -> "Secure pairing"
        DexAccessStage.PROBE_CONNECT, DexAccessStage.CONNECT -> "Connecting to main debugging service"
        DexAccessStage.PROBE_SHELL -> "Verifying Android shell access"
    }

    fun reasonLabel(reason: DexAccessReason, stage: DexAccessStage): String {
        val pairing = stage == DexAccessStage.PAIR_CONNECT || stage == DexAccessStage.PAIR_HANDSHAKE
        val endpointHint = if (pairing) "Reopen the pairing code window, verify its current IP and port, and keep it open" else
            "Check the IP and main port on the Wireless debugging screen; the pairing code window port is not valid here"
        return when (reason) {
        DexAccessReason.INVALID_HOST -> "enter this phone's IP from debugging settings or 127.0.0.1; other device addresses are prohibited"
        DexAccessReason.INVALID_PORT -> "port must be a number from 1 to 65535"
        DexAccessReason.INVALID_CODE -> "a six-digit code from the open system pairing window is required"
        DexAccessReason.REFUSED -> "phone is not accepting connections on this port. $endpointHint"
        DexAccessReason.TIMEOUT -> "timed out. Check the current port, IP and that wireless debugging is enabled"
        DexAccessReason.NETWORK_UNREACHABLE -> "phone address is currently unreachable. Check Wi-Fi connection and IP"
        DexAccessReason.PERMISSION_DENIED -> "Android did not authorize network connection. Grant local network access if requested"
        DexAccessReason.TLS_HANDSHAKE -> "phone did not complete secure connection. Retry activation; if the error persists, send the log"
        DexAccessReason.TLS_PROTOCOL -> "secure debugging exchange failed. Retry activation; if the error persists, send the log from Settings"
        DexAccessReason.AUTHORIZATION_REJECTED -> if (pairing)
            "phone rejected pairing. Open a new code window and retry"
            else "phone rejected saved pairing. Select Pair again and enter a new code; no need to delete application data"
        DexAccessReason.TLS_VERSION_UNSUPPORTED -> "debugging rejected the required secure connection version. Send the log for firmware compatibility analysis"
        DexAccessReason.TLS_PROVIDER -> "Android TLS component did not complete the exchange. Save the log for compatibility analysis"
        DexAccessReason.PAIR_REJECTED -> "code rejected or pairing window closed. Reopen it and enter a fresh code and port"
        DexAccessReason.CONNECTION_CLOSED -> "phone closed the connection. $endpointHint"
        DexAccessReason.IDENTITY_FAILURE -> "could not read or create the application key. Save the log; do not delete application data"
        DexAccessReason.SHELL_REJECTED -> "pairing did not grant shell access. Check the main port and paired device list"
        DexAccessReason.IO_FAILURE -> "phone communication error. Save the log with the failure stage"
        DexAccessReason.LOCAL_ADB_CONFIGURATION -> "could not enable recovery without Wi-Fi. HeadSwap's own pairing and normal debugging configuration are required; another application's existing configuration is not replaced. Send the log or disable this option and retry activation"
        DexAccessReason.LOCAL_ADB_RESTORE_REQUIRED -> "normal debugging mode not confirmed. Enable Wi-Fi and select Activation → Repair activation setup. If debugging is unavailable, run adb usb on a computer"
        DexAccessReason.USB_DEBUGGING_DISABLED -> DesktopUsbDebugging.MISSING
        DexAccessReason.ACTIVATION_BUILD_INCOMPATIBLE -> "this build does not support local run-as activation. Use the officially signed activation-compatible DriveBridge release or the Shizuku backend"
        DexAccessReason.INSTALLATION_PROOF_REJECTED -> "Android did not confirm this installation through run-as. Check the installed build and save the log; do not clear pairing data"
        DexAccessReason.INTERNAL -> "internal connection preparation error. Save the log"
        }
    }

    fun chain(error: Throwable): List<Throwable> {
        val seen = java.util.Collections.newSetFromMap(java.util.IdentityHashMap<Throwable, Boolean>())
        val result = mutableListOf<Throwable>()
        var cursor: Throwable? = error
        while (cursor != null && result.size < 8 && seen.add(cursor)) {
            result += cursor
            cursor = cursor.cause
        }
        return result
    }

    fun classify(error: Throwable): DexAccessReason {
        if (error is DexAccessException) return error.reason
        val causes = chain(error)
        // Inspect known platform tokens only; never return or log arbitrary exception messages.
        if (causes.any { it is SecurityException || it.message.orEmpty().contains("EACCES") || it.message.orEmpty().contains("EPERM") }) return DexAccessReason.PERMISSION_DENIED
        if (causes.any { it is SocketTimeoutException || it is InterruptedByTimeoutException || it is java.util.concurrent.TimeoutException || it.message.orEmpty().contains("ETIMEDOUT") }) return DexAccessReason.TIMEOUT
        if (causes.any { it is NoRouteToHostException || it.message.orEmpty().contains("ENETUNREACH") || it.message.orEmpty().contains("EHOSTUNREACH") }) return DexAccessReason.NETWORK_UNREACHABLE
        if (causes.any { it is ConnectException || it.message.orEmpty().contains("ECONNREFUSED") }) return DexAccessReason.REFUSED
        // Keep diagnostics loadable on the project's JDK 17 host tests. Kadb's Android
        // artifact contains Java 25 bytecode before D8 conversion; referencing its exception
        // types here would load them even while classifying an unrelated platform error.
        if (causes.any { isAdbAuthorizationFailure(it.javaClass.name) }) return DexAccessReason.AUTHORIZATION_REJECTED
        when (tlsSignal(error)) {
            TlsSignal.CERTIFICATE_REQUIRED, TlsSignal.UNKNOWN_CA, TlsSignal.CERTIFICATE_UNKNOWN,
            TlsSignal.BAD_CERTIFICATE, TlsSignal.ACCESS_DENIED -> return DexAccessReason.AUTHORIZATION_REJECTED
            TlsSignal.PROTOCOL_VERSION -> return DexAccessReason.TLS_VERSION_UNSUPPORTED
            else -> Unit
        }
        if (causes.any { it is SSLProtocolException }) return DexAccessReason.TLS_PROTOCOL
        if (causes.any { it is SSLHandshakeException }) return DexAccessReason.TLS_HANDSHAKE
        if (causes.any { it is SSLException }) return DexAccessReason.TLS_PROVIDER
        if (causes.any { it.message.orEmpty().contains("exportKeyingMaterial") || it.message.orEmpty().contains("Conscrypt") }) return DexAccessReason.TLS_PROVIDER
        if (causes.any {
                it.message.orEmpty().contains("Could not exchange peer info") ||
                    it.message.orEmpty().contains("Exchanging message wasn't successful")
            }) return DexAccessReason.PAIR_REJECTED
        if (causes.any { it is SocketException || it is EOFException }) return DexAccessReason.CONNECTION_CLOSED
        return if (causes.any { it is IOException }) DexAccessReason.IO_FAILURE else DexAccessReason.INTERNAL
    }

    internal fun isAdbAuthorizationFailure(typeName: String): Boolean = typeName in setOf(
        "com.flyfishxu.kadb.exception.AdbPairAuthException",
        "com.flyfishxu.kadb.exception.AdbAuthException",
    )

    /** Whitelisted TLS alerts only. Neither arbitrary exception messages nor credentials escape. */
    enum class TlsSignal {
        CERTIFICATE_REQUIRED, UNKNOWN_CA, CERTIFICATE_UNKNOWN, BAD_CERTIFICATE, ACCESS_DENIED,
        PROTOCOL_VERSION, WRONG_VERSION_NUMBER, BAD_RECORD_MAC, DECRYPTION_FAILED, UNEXPECTED_MESSAGE,
        HANDSHAKE_FAILURE, NONE
    }

    fun tlsSignal(error: Throwable): TlsSignal {
        val causes = chain(error)
        if (causes.none { it is SSLException }) return TlsSignal.NONE
        for (cause in causes) {
            val tokens = cause.message.orEmpty().uppercase(Locale.ROOT).replace(Regex("[^A-Z0-9]+"), "_")
            for (signal in TlsSignal.entries) {
                if (signal != TlsSignal.NONE && Regex("(^|_)${signal.name}(_|$)").containsMatchIn(tokens)) return signal
            }
        }
        return TlsSignal.NONE
    }

    /** Only exception class names and our own frame names/line numbers, never messages. */
    fun safeTrace(error: Throwable): String = chain(error).joinToString(" <- ") { cause ->
        val name = cause.javaClass.simpleName.filter { it.isLetterOrDigit() || it == '_' }.take(80)
        fun frameName(value: String) = value.filter { it.isLetterOrDigit() || it in "_$<>" }.take(80)
        val frames = cause.stackTrace.filter { it.className.startsWith("com.headswap.desk.") }
            .take(5).joinToString(",") { "${frameName(it.className.substringAfterLast('.'))}.${frameName(it.methodName)}:${it.lineNumber}" }
        if (frames.isEmpty()) name else "$name{$frames}"
    }
}
