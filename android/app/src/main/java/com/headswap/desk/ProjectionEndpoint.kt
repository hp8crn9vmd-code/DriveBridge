package com.headswap.desk

import android.content.Intent

/**
 * Protocol integration seam (PI-1): a non-CarLife projection route (Android Auto, CarPlay) that a
 * [BridgeService] subclass runs instead of the native CarLife path.
 *
 * [BridgeService.endpoint] returns null in the base class, so native CarLife behaviour is unchanged.
 * Only a subclass (for example [AutoService]) supplies an endpoint, and only when started for a
 * non-CarLife route. The endpoint then owns the service's start commands and teardown.
 */
internal interface ProjectionEndpoint {
    /** Handles one start command; returns the Service start mode. */
    fun start(intent: Intent?, startId: Int): Int

    /** Ends the current session because the user selected another projection route. */
    fun stopForRouteChange()

    /** Releases receivers, sockets and workers; called once from the service's onDestroy. */
    fun close()
}
