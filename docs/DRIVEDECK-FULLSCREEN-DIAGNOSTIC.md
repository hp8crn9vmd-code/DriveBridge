# DriveDeck full-screen window verification

Local retest on November 9, 2026; no publication was performed.

## Observations

- After switching from the Settings + Clock tiles to full-screen Settings, the old QA predicate failed the check on Android 13–16. Images before teardown were preserved: API 34 showed a black background with buttons; API 35/36 showed the Settings background and buttons without content.
- API 33 and API 35 logs contain one Settings launch on the fullscreen-child display. There is no subsequent Settings launch from a tile before teardown. The hypothesis of competing automatic tile recovery is unconfirmed.
- The live API 36 snapshot (`api36-live-07-activity-build38-qa40.txt`) shows Settings on the correct full-screen display 10, with former display 8 empty. Settings is `RESUMED`, `visible=true`, but `reportedDrawn=false`. The corresponding WindowManager dump shows the starting window, while the Settings Surface itself has not yet appeared. This demonstrates correct placement and incomplete rendering at that moment.
- Saved main33 + QA34 on the same API 36 also fails the old check (`api36-fullscreen-baseline33-qa34.txt`). Thus the failure cannot be attributed to VDM introduction. Activity, TextureView, application launch and DriveDeck modification code have not changed since main33; the LOCAL wrapper calls the previous create/resize/release methods.
- API 37 produced visually complete Settings with both buttons (`api37-vdm-dd-fullscreen-failed40.png`), incorrectly rejected by the old predicate. Its sampling grid has only 105 dark pixels against a threshold of 250, despite text being distributed across 14 vertical bands.

Artifacts are outside Git: `artifacts/runtime-qa/0.6.0-vdm-local/` and `artifacts/runtime-qa/0.6.0-vdm/` in the project working directory.

## Verification fix

The old test accepted the contents of `AtomicReference` immediately after the Activity appeared. It could still contain the previous two-tile frame. After a fixed second it made a single check and stopped the session, even if Settings was still undergoing a configuration transition.

The test now first checks the actual fullscreen-child, Settings placement and Android confirmation of a rendered visible Activity. It then requires two fresh parent-display frames containing content. For a static interface, QA requests rendering only from its own consumer. The total wait remains 20 seconds. An empty background and floating buttons alone are rejected: text must appear in at least five vertical bands, and light content in the right half is also checked. On failure, activity/window dumps are saved before displays are released.

This is a QA change. No delays, relaunches or task moves were added to production.

## Retest result

On API 36 main42 + QA43, the check passed: Settings was fully rendered on the fullscreen-child, fresh frames arrived, and one real DOWN/UP on the floating Home button restored the two DriveDeck tiles. The Settings screenshot was reviewed; after Home, the initial What's New window and DriveDeck tutorial remained over both visible tiles. This is not represented as a clean home screen.

Evidence: `api36-fullscreen-build42-qa43.txt`, `build42-qa43-sha.json`, `api36-build42-qa43-qa-drivedeck-fullscreen-proven.png`, `api36-build42-qa43-qa-drivedeck-home-proven.png` in `0.6.0-vdm-local`. The successful API 36 test does not replace retesting API 33–35 and VDM API 37.
