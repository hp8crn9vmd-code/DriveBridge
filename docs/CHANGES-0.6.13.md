# HeadSwap Desktop 0.6.13

Changes since 0.6.3:

- **CarLife audio and video are synchronized using capture and transmission timestamps.** When the connection slows down, HeadSwap drops stale video and resumes with a fresh keyframe. If the head unit itself delays the picture, a separate calibration can be configured for its model.
- **First launch has three steps:** components, permissions and activation. HeadSwap and DriveDeck permissions are shown separately. On the last step, activate the application through Wi-Fi, Shizuku or a computer and complete setup immediately.
- **More reliable desktop activation and recovery.** Code entry within the application, notification replies and access rechecks after reconnecting have been fixed.
- **Street names in the instrument cluster and HUD** can be enabled separately. Long names are shortened for compatible head units; album artwork thumbnail transmission has also been updated.
- **Phone screen control** has its own settings item. Duplicate settings links have been removed, and help opens from a small information icon.

Update HeadSwap over the installed version and activate access again. If DriveDeck **0.6.9 (334)** is already installed, it does not require an update. [Installation and activation](https://github.com/SadykovIV/headswap_desk/blob/v0.6.13/INSTALL.md) · [Tests and measurements](https://github.com/SadykovIV/headswap_desk/blob/v0.6.13/docs/TESTING-0.6.13.md).
