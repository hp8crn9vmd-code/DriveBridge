# Negotiated edge workspace, protocol preparation

Transaction IDs 0–9 are unchanged. IDs 10–11 and capability bit 10 introduce a revisioned workspace request and read-only observed status. All existing split, launch, chrome capabilities are required. Nonzero dock, explicit edge values, bounded ratio and positive revision are validated. The host uses the existing current-session, UID, selection, parent proof and foreground observation gate; both observation calls share the old read rate limit.

The capability is intentionally NOT advertised by AndroidDesktopActivity in this commit: it supplies neither workspace callback. The Launcher has only worker-thread wrappers, no edge settings yet. The next stage must implement actual geometry placement and confirmed observation before exposing the setting. Do not interpret a queued request as proof of applied geometry.
