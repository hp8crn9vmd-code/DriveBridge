# Functional localization follow-up

Baseline: HeadSwap Desktop v0.6.13 and DriveBridge commit ef466040f4f89d0a928240cb9819dc8943d5e6df.

The previous automated review identified 2,149 changed non-Latin string lines across 183 Kotlin files and flagged 740 candidates. A narrower search identified 41 candidate lines containing explicit string comparison, regex or related operations. These are candidates, not a count of bugs.

Verified producer/consumer pairs by inspecting both source locations: AA TCP connected, AA server unavailable, socket/TLS errors, TLS handshake timeout, transcoder dropped count, USB loss, grace duration, and Android Desktop loading states. Navigation patterns preserve legacy Cyrillic matching through Unicode escapes. Historical diagnostic compatibility has dedicated legacy fixtures. This is not a proof of full behavioral equivalence.

Found an inherited UI mismatch: the connection summary recognized AA status but not the DeX single-encode status emitted by AaBridge. Both summary consumers now share one predicate; regression coverage checks USB, Wi-Fi, stopped and reconnecting cases. No transport, video or authentication implementation changed.

The first-run UI and component screen now identify DriveBridge and link to the verified offline companion preparation page. Signature validation remains unchanged.

Vehicle tests and Android 12 compatibility are excluded from scope. Full build and tests are required before merging.

## Additional identity review

The desktop activation screen, permission descriptions and phone pairing notifications use the DriveBridge display name. Package IDs, ADB commands, intent actions, notification channel IDs and external component publisher identifiers remain unchanged. The upstream CarBridge asset naming convention and publisher pin are retained intentionally.

The optional companion is prepared using the published code334 signature-only patch. Download the original adapted APK and offline HTML patch from the component release page, select the original file, reconstruct the verified APK and install it manually. The previous differently signed companion must be removed after backup. No private signing key is included in the patch. The SHA-256 and matching certificate are verified by the companion workflow; this does not claim runtime testing.

## Independent diagnostic versions

The upstream diagnostic rules contain seven fixed-in thresholds and an old-version rule using the upstream 1.x/2.x release series. DriveBridge uses its own 0.x series. Live DriveBridge analysis now skips the upstream-only old-version verdict and does not infer that an upstream version threshold establishes a DriveBridge fix. Symptom rules still run and retain relevant remediation. Historical upstream fixtures continue to use the original version policy. Added regression coverage for both version namespaces. No rule thresholds or protocol engines changed.
