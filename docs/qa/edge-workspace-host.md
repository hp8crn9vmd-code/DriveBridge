# Edge workspace host implementation

This branch connects the negotiated request to the actual host compositor. The edge request has session-scoped increasing revisions and replaces the optional legacy music column. Single and split placement use the shared absolute geometry with child-local offsets. Layout observation is captured on the UI thread only after actual view bounds and z-order match, then published through the existing authenticated Binder read gate. The old dashboard and split requests clear edge mode; teardown revokes it. Insufficient space returns to a visible profile rather than claiming an applied geometry.

This is a development implementation. Bounds observation verifies view placement, not decoded video, actual touch delivery or third-party task rendering. The Launcher must be wired to the negotiated request and observed revision before exposing the setting. Full runtime matrix remains required before release.
