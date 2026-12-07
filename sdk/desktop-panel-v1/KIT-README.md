# HeadSwap Profile SDK v1 for Android

[Full developer guide](DEVELOPER-GUIDE.md) · [Custom desktop example](STARTER.md).

Building requires JDK 17 and Android SDK Platform 37. Head unit verification requires [HeadSwap Desktop 0.5.1](https://github.com/SadykovIV/headswap_desk/releases/download/v0.5.1/HeadSwap-Desktop-0.5.1.apk) and an Android 13+ phone. The kit contains the session SDK as an AAR, corresponding sources with tests, AIDL, three example APK projects in source form and Gradle Wrapper. Profile API v1 is also supported in HeadSwap Desktop 0.5.0.

To obtain your **own** independent project, extract the ZIP, open a terminal at its root and run:

```sh
python3 tools/new_profile.py ../RouteBoard --package org.example.routeboard --mode routeboard --name "My Desktop"
cd ../RouteBoard
./gradlew :app:assembleDebug
```

For Windows, use `py -3` and `.\gradlew.bat`. The APK is `app/build/outputs/apk/debug/app-debug.apk`. Install it, stop projection and select your name in **Profile on the HeadSwap home screen**. Confirm the publisher and connect the head unit.

Ready-made variants can be built from the SDK root without the generator:

| Gradle task | Output |
| --- | --- |
| `:app:assembleStarterDebug` | Starter desktop: full-screen launcher, its own catalog and dock, real application window and music panel |
| `:app:assembleExampleDebug` | Demo panel: minimal Activity, launch request and size verification |
| `:app:assembleCarbridgePreviewDebug` | HeadSwap music panel: media and user consent. The Gradle variant name is historical; this is an independent HeadSwap example. |

`libs/headswap-desktop-profile-sdk-v1-dev.aar` can also be added to an existing project. Build the library alone with tests using `./gradlew -p sdk-source assembleRelease testDebugUnitTest`. See `LICENSE` for distribution terms.
