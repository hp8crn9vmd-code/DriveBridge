# Ending an old session during USB reconnection

This is a separate CarLife lifecycle fix. It **does not explain or fix the DriveDeck ANR** reported by the user. A USB EIO error alone does not prove a defective cable either.

## Confirmed sequence

In the 0.5.1 log, after EIO at 18:14:59 the old source was retained for the usual eight seconds. A new USB start was requested at 18:15:07.226; the old source acknowledged closure at .259. The new session had already opened USB at .265 and started the protocol, but at .284 it was closed with the reason "service destroyed" (translated). The next attempt twenty seconds later started successfully.

The 0.5.1 code and previous 0.6.0 code called unconditional `stopSelf()` from `finish()`. Old source completion could occur between Android accepting the new request and delivering it to `onStartCommand`. Checking only `session == null` therefore does not protect a new request still queued by Android.

## Changes

- The service stores the most recently delivered `startId` and stops itself through `stopSelfResult(startId)`. This API also checks start requests accepted by Android but not yet delivered to the service. If stopping is refused, foreground state, wake lock and connection resources are retained. [Android Service contract](https://developer.android.com/reference/android/app/Service#stopSelfResult(int)).
- The previous source ACK is handled only by its own current host. It does not modify recovery or the new owner's state.
- Reconnection atomically reserves a live host and cancels its grace period before creating a new `CarLifeSession`. Previously the `isDead` check and timer cancellation were separate, and a late `onUsbSessionStarted()` refusal was ignored.
- Every grace period has a distinct identity: an old callback already dequeued by the scheduler cannot close the next grace period after rapid disconnection.
- If the period has expired, a new host is created; source startup still waits for an actual closure ACK from the predecessor. Grace duration remains **8000 ms**.

## Verification

Deterministic regressions were added: a new Android request arriving before the old stop preserves foreground state and wake lock; cleanup runs only after an accepted stop; an old grace callback cannot close a reserved host or the next grace period; an expired host is not reused and replacement waits for ACK. These checks do not increase the timeout or depend on phone model.

Local 0.6.0 build57 passed: 1,252 application tests (1,225 successful, 27 previous AA skips), seven SDK tests, no errors. All five new regressions passed; lint reported zero errors and 156 warnings. Main APK: `641adc3630e4d9d2685cc366abd789ba246b02c57038209e808e29554f079f07`. Physical USB reconnection has not yet been repeated with this build.

The cause of the DriveDeck ANR remains unconfirmed: the colleague's phone system hang report is unavailable. At the user's request, further analysis of this case was postponed; a DriveDeck update is not considered a proven ANR fix.
