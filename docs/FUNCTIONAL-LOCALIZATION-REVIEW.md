# Functional localization follow-up

Baseline: HeadSwap Desktop v0.6.13 and DriveBridge commit ef466040f4f89d0a928240cb9819dc8943d5e6df.

The previous automated review identified 2,149 changed non-Latin string lines across 183 Kotlin files and flagged 740 candidates. A narrower search identified 41 candidate lines containing explicit string comparison, regex or related operations. These are candidates, not a count of bugs.

Verified producer/consumer pairs by inspecting both source locations: AA TCP connected, AA server unavailable, socket/TLS errors, TLS handshake timeout, transcoder dropped count, USB loss, grace duration, and Android Desktop loading states. Navigation patterns preserve legacy Cyrillic matching through Unicode escapes. Historical diagnostic compatibility has dedicated legacy fixtures. This is not a proof of full behavioral equivalence.

Found an inherited UI mismatch: the connection summary recognized AA status but not the DeX single-encode status emitted by AaBridge. Both summary consumers now share one predicate; regression coverage checks USB, Wi-Fi, stopped and reconnecting cases. No transport, video or authentication implementation changed.

The first-run UI and component screen now identify DriveBridge and link to the verified offline companion preparation page. Signature validation remains unchanged.

Vehicle tests and Android 12 compatibility are excluded from scope. Full build and tests are required before merging.
