# DB-P01 — split restore regression

Failed run: https://github.com/hp8crn9vmd-code/DriveBridge/actions/runs/47894596669 (artifact 16094013246). Both candidate APKs built. The saved pair was valid and both apps were available. The Launcher logged restore-request, then host-layout-reservation-rejected, then a confirmed single hidden workspace (edge 2, split=false, visible=false); no layout-request-accepted callback or pane launch was logged. The fixture and Settings tasks never appeared. There was no crash in the artifact.

Source inspection identifies a competing dashboard layout update that can increment workspaceTicket and silently discard the pending split callback. That is consistent with the trace, not yet a proven causal runtime result. The candidate fix invalidates previous dashboard work when a split transaction begins, defers layoutChanged while splitPending, guards queued dashboard publication and callbacks, and republishes after success/reset or failed pane replacement. The existing admission checks, observed geometry, task identity, touch and saved-record criteria remain unchanged. A viewport change during an active request may still require bounded retry/reset; do not assume the new size is applied until observed.

Acceptance: rerun the exact failed split and reconnect scenario against the corrected Launcher, then catalog resize on the same paired candidate. Verify no fallback, no weakened assertions and actual task/record observations. No release or phase acceptance until the result is recorded.

Pinned corrected Launcher: d86cc5e1e9b48afbb25cd9288fc3c16ef39f9401
