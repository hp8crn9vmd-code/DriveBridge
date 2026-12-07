# Manual verification of HeadSwap Desktop 0.6.0

Publication of version 0.6.0 was authorized by the user after installing and activating the verified build on Samsung. Remaining hardware limitations are listed below. The APK installs over 0.5.1 while retaining settings. Reactivate access after installation. Before testing in a vehicle, stop and park.

## New block-based menu and disabled notification shade — build58

Main APK58: `9fcba210b789d12a48a3841646e1c43a0d78f23e95b5f837533491baa2ebd7c9`. Build, 1254 app tests (1227 passed, 27 existing AA skips), 7 SDK tests, and lint completed without errors; lint reported 156 warnings. QA59 changes only test desktop cleanup before separate activation verification; user APK58 is unchanged.

Android13–17: PASS for flat blocks, persistence of parameters and scroll position after Activity recreation, a single nested permissions page, colored statuses, activation without repeating the wizard, and two successive component cards. A safe test monitor intercepted the system APK picker; component downloading and installation were not performed in this scenario.

On these versions, disabling HU overlay, model, capability, and gateway was separately confirmed even with the enabled preference retained. A real notification reaches the shared HUD listener, and the independent pairing service displays RemoteInput for code entry. This does not verify TLS pairing, an actual HUD maneuver, or music. The initial QA58 failure is retained: it attempted app activation while its own test desktop was active, which was correctly rejected. QA59 releases that display first.

Main APK58 was installed on Samsung, its SHA-256 match confirmed, and reactivation returned `HEADSWAP_READY`. DriveDeck profile, 8 Mbps bitrate, enabled USB audio, and disabled panel control were retained. The appearance of blocks, permissions, and component catalog was checked against actual Android13 screenshots. Earlier notification-shade tests below describe a disabled implementation, not a currently available feature.

The Android13–17 matrix is complete: settings13/16 checked with QA58, settings14/15/17 with QA59, and disabled shade on all five versions with QA59. All use unchanged main APK58. Results are alongside the repository in `artifacts/runtime-qa/0.6.0-notifications` and `0.6.0-notifications-disabled`.

## Current checkpoint: independent display and new interface

Earlier matrices below are retained as history with build numbers. The checkpoint for core mechanisms before settings were split is build47: main SHA-256 `aecee6de83b83ef3c4c610eb911567c7b79cd1cba19f80c95f76706ea8e6f8b8`, QA `9a45e04b7a78809ca64ec0670e1fc88b625fccce12a27a8491cc0491b706740b`. Version 0.6.0 / code43, private protocol18. Main module: 1247 tests, 1220 passed, 27 existing AA skips; SDK: 7 passed. No errors. Lint: 0 errors, 156 warnings.

- Production VDM on Android 17 passed actual PIN locking: frames and touches continue; child windows are created and released, resize works, and a new parent starts while the phone is locked.
- Android 13–16 passed PIN isolation, hardware input, and catalog again on the LOCAL backend. Actual independence is verified; LOCAL windows may have different independent groups. The shared group requirement for a family applies to VDM.
- Gboard on Android 17 is visible on the virtual display while the phone panel is off and accepts letters; Back hides the keyboard and retains the field. Screenshots and verification refer to QA45.
- VDM audio capture was confirmed with PCM signals for music, navigation, and assistant while the panel was off; the ALARM negative control is not captured.
- On Samsung build42 the user confirmed the side button: map and touch continue to work. Actual state: phone keyguard locked, physical group in DOZE, virtual family on.
- On the same Samsung, activation was performed from the phone, followed by physical USB reconnection while locked. App access persisted, the separate host recovered through saved Wi-Fi pairing, and video and music resumed. Wi-Fi was enabled: this does not demonstrate recovery of a dead host without a network. Port 5555 was not enabled.
- On Samsung build46 with DriveDeck code333, actual Yandex Navigator delivered an arrow and distance over USB to the emulator. Guidance persisted and changed: maneuver 3/2000 m changed to 12/2100 m, then distance changed between 2000/2100 m. This confirms a live source and transport; physical Honda has not yet been tested. The receiver also displays the current music title and artist.
- Android 13–16 / main47: the owned fullscreen window actually rendered, the second slot was rejected, and the previous embedded window was retained. A request from a separate APK with a different UID was rejected before allocating resources. Android 13 and 16 verified settings at 320dp/1.3 and 360dp/1.8, shared code entry from app and notification, rejection of stale actions, cancellation, and unavailable channels. The main screen and three initial setup steps were visually checked on Android 13.

The new `Headswap-desk.png` icon was checked on main42: adaptive icon, main screen, and placeholders at 1280×720,1024×768,640×480. The image was not regenerated.

### Build 48: launching apps from notifications

Build48: main SHA-256 `5f6c66e192e0fc66c6af686a1359d9789b1f24b8631cab102cb4b470288b9b25`, QA `2f200caa7066b2baf470d8530a272397759459af6a8fa4100f212b861b948a24`. Full build, 1247 app tests (27 AA skips), 7 SDK tests, and lint finished without errors. Added the explicit Activity PendingIntent sender mode required by Android; it applies only from an owned visible window after verifying the current user tap. Fixed cleanup of unused single-use requests when a notification session ends. The new runtime matrix checks actual Activity launch, not merely card presence.

### Settings sections and hardware Back — build53

Main53 SHA-256 `32d66e62a66afacf885275af5205f2cd8d142c5dc8c40ea8aa94878ecbb1b9dc`. Full build, 1247 app tests (27 existing AA skips), 7 SDK tests, and lint finished without errors; lint reported 156 warnings. All previous settings were moved into seven sections without changing persistence keys. The dimming method and timer remain visible even when the feature is disabled. [Complete item distribution](SETTINGS-UX-0.6.0.md).

Android 13 and 14 with main APK55 and QA55, and Android 16 and 17 with main APK53 and QA54, confirmed all seven pages, actual switches and navigation, persistence of selected values, page restoration after Activity recreation, and hierarchical Back. Geometry was checked at 320 dp / font scale 1.3 and 360 dp / font scale 1.8. Accessible button semantics are verified on the actual row in the window: the initial check of a detached test View was incorrect and fixed only in QA54. The section list, phone screen with control disabled, and HUD were visually verified; text is not clipped. Original results: `artifacts/runtime-qa/0.6.0-notifications/api36-settings-build54.txt`, `api37-settings-main53-qa54.txt`, `api33-settings-build55.txt`, `api34-settings-build55.txt`. On Android 16, actual taps additionally verified HUD → Permissions → Back → HUD → Back → section list.

Notifications on Android 16 and 17 passed the full runtime scenario with main53: actual tap in DriveDeck, card opening in a child window, real app pixels, hardware Back, rejection of a callback after another touch/return Home, restoration of previous tiles, and canceled notification. This separately confirms fullscreen hardware Back; it is not substituted by an on-screen button tap.

### Final build 55: precise permission status

Main APK 0.6.0 / code43: `5e98b5962acbda1c31b43a379c89733322a52688c96df09ccc6c09e47a00386a`. The main change from 53 is permission status and navigation to the disabled pairing channel. Full build, the same 1247 app tests (27 skips), 7 SDK tests, and lint finished without errors; 156 lint warnings remain. Both APK signatures were verified; DriveDeck remains code333, SHA-256 `fcb5e530386a8d9bb40de5fec8906d633366bd0c103466d31c09e6b48eef6dec`.

On Android13, only the system pairing-code entry channel was manually disabled, while app notification permission remained granted. The section list shows that code-entry notification setup is required, the permissions page identifies the disabled channel, and its row opens that exact Android channel. Enabling the channel restores status. Original PNG/XML: `api33-main55-channel-*` and `api33-main55-permissions-*`. The complete section list was captured from the actual app at 360×800 dp (`api33-main55-settings-index-800dp.png`), without image editing.

### Completed notification and Back verification

Final matrix for the new notification path: Android13/14 — main55, QA56; Android16/17 — main53, QA53. All four versions confirmed the standard DriveDeck icon area, an actual card tap, migration of an existing Activity to the managed display, actual app pixels, hardware Back, cancellation of stale Back after touch/Home, restoration of two tiles, and rejection of a canceled notification. Android13/14 used legacy KeyEvent; Android16/17 used predictive callback. The initial 13/14 test incorrectly registered only the predictive callback: the real window closed with standard Back, but the test did not record a marker. The QA56-only fix added the second public handler; production has not changed since55. Details and exact artifacts: [NOTIFICATION-SHADE-INTEGRATION.md](NOTIFICATION-SHADE-INTEGRATION.md). Android15 was not initially included in this rerun. During the subsequent 19-requirement audit, main55/QA56 Settings and drivedeck-notifications ran on Android15: both PASS, hardwareBack `back display=5 via=legacy`. Actual card/pixels/Home and stale actions were checked; evidence: `api35-settings-main55-qa56.txt`, `api35-drivedeck-notifications-main55-qa56.txt`, `api35-main55-qa56-results.json`. The new notification path has now been tested on Android13–17.

### Latency after locking

On a disposable Android17 instance, 72 touches were measured on a test Activity: no increasing latency was detected during 3 minutes of PIN locking. Median time to a new frame before/after locking was 62 ms and 39–53 ms; this is not an end-to-end measurement of actual CarLife and Yandex.

On Samsung build46 the early aggregate contains 471 events: average queue time 0.30 ms (maximum 15.99 ms), injection 1.94 ms, maximum depth 2. The late aggregate approximately 15 minutes later contains 56 events: average queue time 10.82 ms (maximum 49.01 ms), injection 4.63 ms, depth up to 6. No errors. Gesture intensity differed, so these samples cannot be considered evidence of progressively increasing latency; a temporary queue increase was recorded. The receiver continued displaying around 30 fps; video byte queue and transport write time remained zero in the aggregates. Observations do not measure complete Yandex and decoder latency, and the encoder aggregate excludes frames older than two seconds. The user-reported slowdown is not yet declared fixed. Raw data and calculation: `samsung-vdm/input-aggregate46-analysis.json` in local artifacts.

Publication is deferred. Wireless radio transport, output to a physical Honda, and final audio/video synchronization remain subject to manual acceptance.

## Quick walkthrough

1. Activate HeadSwap on the phone over Wi-Fi. For new pairing, leave the Android code window open and enter the code through the HeadSwap notification. Wait for active access. Check the new `headswap-desk` entry in wireless debugging.
2. Check DriveDeck and CarBridge in Components. Install the desired profile, select it on the main screen, and connect USB. Check the home screen, two apps, keyboard, and ordinary touches.
3. Press Back with the keyboard open. Press twice to return Home. Check rotation and OK on the hardware knob. Invoke the voice assistant using the vehicle button if the installed app supports external voice input.
4. Select 2, 4, and 8 Mbps in turn, then a permitted custom bitrate and custom resolution, reconnecting after changes. Compare moving maps and video. Element density and resolution must not change with bitrate.
5. Play music and check title, artwork, and track switching. Disconnect and reconnect USB. Verify automatic pause and resume with autoplay enabled. Repeat with autoplay disabled: music must not start by itself after connection.
6. HU notification shade is temporarily disabled: its switch is inactive, and tapping the DriveDeck icon area does not open the HeadSwap shade. Separately verify that phone pairing notifications and navigation guidance still work.
7. Check panel dimming timer and double tap. Review independent-lock status. If confirmed, press the side button separately and verify that the head-unit desktop remains active. If isolation is unsupported, use HeadSwap panel dimming.
8. If the head unit supports wireless CarLife, select Wi-Fi on the main screen, choose the car, and connect. Check audio, input, stop, reconnection, and transition to USB. This step is not applicable to USB-only head units.

## Synchronization verification

Use a short video with a simultaneous flash and audio signal. Check playback start, pause, seeking, swapping DriveDeck apps, and reconnection. Record the audio output method separately: CarLife or Bluetooth. If latency appears only after a particular action, export the log immediately afterward.

В локальном комплекте есть `HeadSwap-AV-Sync-24s.mp4`: белая вспышка и короткий тон каждые две секунды. Откройте его в используемом видеоплеере на ГУ. Сравните полноэкранный режим и окно DriveDeck, затем поменяйте окна местами и повторите. При необходимости снимите экран ГУ вместе со звуком его динамиков другим устройством, не меняя способ записи между попытками. В самом декодированном файле начала сигналов совпадают с точностью 0,1 мс; задержка плеера, ГУ и записи в это число не входит. На первом импульсе возможен запуск аудиотракта — сравнивайте также следующие.

В журнале 0.6.0 строки `DESKTOP AV` показывают задержку записи видео, ожидающие видеобайты и просроченные аудиопакеты. Они помогают отделить очередь HeadSwap от задержки проигрывателя или магнитолы.

## Автоматическая проверка

Проверены отдельные одноразовые эмуляторы Android 13–17. Android 10–12 не входят в поддерживаемый диапазон: минимальный SDK проекта — 33. Основной APK функциональной сборки 21: `fa2d7b4bd37aabd172a676a9331b77847dcd5494b5e97cefc49219c7fd780272` (SHA-256). Пересборка инструментального APK 22 уточнила проверку изображения полноэкранного окна, основной APK не менялся.

После функциональных проверок в сборке 23 заменено оформление. Итоговый APK 0.6.0 code43: `23238ab77ebe100de321701bf63f03f50120421b87e977862dd06f0b0d187a3b` (SHA-256). Сборка успешна; 1188 модульных тестов: 1161 успешный, 27 пропущены из-за отсутствия сертификатов Android Auto, 0 ошибок. Lint: 0 ошибок, 141 предупреждение. Полная функциональная матрица ниже относится к указанным функциональным сборкам; замена изображений отдельно проверена на итоговом APK.

| Проверка | Android 13 / API 33 | Android 14 / API 34 | Android 15 / API 35 | Android 16 / API 36 | Android 17 / API 37 |
|---|---|---|---|---|---|
| Родительский и дочерние экраны, DPI телефона не меняется | Да | Да | Да | Да | Да |
| Одинарный/двойной Back, DPAD и OK на дочернем экране | Да | Да | Да | Да | Да |
| Политика локальной IME, восстановление после разрыва служебного канала | Да | Да | Да | Да | Да |
| Захват звуковых категорий музыки, навигации и помощника; отрицательный контроль ALARM | Да | Да | Да | Да | Да |
| Пауза при потере транспорта, продолжение и выключенный автозапуск | Да | Да | Да | Да | Да |
| Обложка медиасессии и её удаление | Да | Да | Да | Да | Да |
| Настройки при двух размерах экрана и увеличенном шрифте | Да | Да | Да | Да | Да |
| Шторка: настоящее уведомление, один тап, удаление окна после сеанса | Да | Да | Да | Да | Да |
| DriveDeck 0.6.9 code332: два приложения, Домой сохраняет пару, телефонный HOME неизменён | Да | Да | Да | Да | Да |
| Проверка пакета, подписи и целостности DriveDeck / CarBridge | Да | Да | Да | Да | Да |
| Выключение панели, возврат по таймауту и потере связи | Да | Да | Да | Да | Да |
| Изолированная группа экрана при настоящей PIN-блокировке телефона | Да, группа 1 | Да, группа 1 | Да, группа 1 | Да, группа 1 | Нет, группа 0 |

Проверка PIN-блокировки измеряет реальные состояния дисплеев: телефон выключен и защищён блокировкой, отдельный экран остаётся включённым. Содержимое произвольных сторонних приложений этим тестом не просматривается. На Android 17 прошивка оставляет обычный виртуальный экран в группе 0; приложение показывает отсутствие независимой блокировки и предлагает гашение панели HeadSwap. Обход PIN или отключение системной блокировки не применяются.

DriveDeck отдельно проверен на Android 14 в полноэкранном режиме: окно заполнилось изображением, одно касание настоящей кнопки «Домой» вернуло два ранее открытых приложения. CarBridge проверен как устанавливаемый и проверяемый компонент; это не утверждение о проверке всех его функций.

Настоящее сопряжение с системной беспроводной отладкой через ответ в уведомлении завершилось статусом READY на Android 17. Дополнительно проверены действия уведомления, повтор после неверного кода, отмена и отклонение старого ответа. Полный сетевой цикл сопряжения на Android 13 не подтверждён: эмулятор потерял ADB во время подготовки. Уже завершённые проверки рабочего стола Android 13 от этого не изменились.

Матрица собиралась последовательно: общие проверки Android 13/14 выполнены на промежуточных сборках с повторением затронутых сценариев после изменений; Android 15 полностью проверен на сборке 19, Android 16 — на итоговой 21. Android 17 прошёл общие проверки и повторные проверки медиа, компонентов и шторки после изменений. Новая политика безопасного запуска помощника покрыта модульными тестами; нативный Samsung DeX, резервный запуск SecondaryLauncher через ADB и голосовой вход конкретной версии Яндекса требуют Samsung и установленных приложений.

Локальные первичные результаты находятся в `artifacts/runtime-qa/0.6.0-input-matrix` рядом с репозиторием: по одному журналу на версию и проверку, `matrix-status.json` и SHA-256 использованных APK. Дополнительные результаты компонентов Android 13 — в `artifacts/components-20261109/final-qa-api33`.

Эмуляторы не заменяют реальную проверку Bluetooth/Wi-Fi Direct, микрофона автомобиля, задержки его декодера, аппаратных кнопок конкретной магнитолы и обложек на приборной панели. Защищённые системные окна телефона вправе скрывать несистемные оверлеи, включая шторку на другом дисплее; при проверке шторки на телефоне должен быть обычный экран, например домашний.

## Новое оформление

По последнему выбору пользователя ресурс и изображение в документации заменены исходным `Headswap-desk.png` без изменения пикселей и прозрачности; SHA-256: `455c1cc851ae90c80f01e3e2e0d36124b22a057b7605c8ecb8f8c50fcd871302`. Иконка использует адаптивную рамку, а статусная и тематическая иконки — одноцветное изображение магнитолы и телефона. Цветные изображения отображаются без тонирования. Новый PNG проверен на main42; описанные ниже снимки build23 относятся к предыдущему изображению.

На Android 14 итоговой сборки 23 проверены главный экран при ширине 360 dp, первый шаг настройки и раскрытое уведомление ввода кода. Проверены настоящая адаптивная иконка и общий для USB/Wi-Fi путь рендеринга заглушки в 1280×720, 1024×768 и 640×480. Изображение, название и статус не обрезаются. Кэш изображения ограничен 512×512 и повторно используется. Снимки и результат инструментальной проверки — в `artifacts/runtime-qa/0.6.0-branding` рядом с репозиторием. Полная функциональная матрица не повторялась ради изменения изображений.

## Повторный аудит после запроса перепроверить все требования

Сборка 26 включает исправления, найденные повторным аудитом. Основной APK: `011d4f4782b98e4f214b341653d75f1398f4d7155e4abbcbbdfcc281f9e4b4be`. Сборка обоих APK успешна; 1217 модульных тестов, 1190 успешных, 27 пропущенных по прежней причине сертификатов AA, ошибок нет. Lint — 0 ошибок и 138 предупреждений. [Отчёт по каждому требованию](AUDIT-0.6.0.md) отдельно перечисляет неполные функции и аппаратные ограничения.

Новые проверки используют реальные PendingIntent уведомления, собственные виртуальные дисплеи, отдельный APK компонента, MediaCodec и сокеты TCP. Для callback компонента признак готового беспроводного транспорта задаётся тестовым стендом: это проверяет запуск окна и диалог управления панелью, но не Bluetooth, Wi-Fi Direct или физическое питание телефона. Проверка обложек проходит через настоящий сериализатор `CarLifeSession` в записывающий тестовый приёмник USB/TCP6; это не проверка изображения на приборке.

В `surface-timing` EGL-производитель передаёт кадр со временем на 200 мс раньше подачи. Проверяются реальный выход MediaCodec, сохранение времени следующего кадра через ограничитель FPS, монотонный статический повтор и шкала времени приватного VirtualDisplay/ImageReader. Это проверка времени захвата и кодирования, а не измерение звука из динамика ГУ.

Первичные результаты повторных запусков находятся в `artifacts/runtime-qa/0.6.0-audit` рядом с репозиторием. Неудачные исходные запуски сохранены с номером сборки, а не удалены из истории. Полная предыдущая матрица не повторяется без причины: повторно выполняются затронутые новым кодом сценарии.

### Завершённая контрольная точка перед адаптацией VDM

Основной APK build33: `e6e5b32dff72354005486f74e995a472502c4d559e14da44e6a627fdb704e021`. Private protocol17. Полная сборка прошла: 1217 модульных тестов, 1190 успешных, 27 прежних пропусков AA, 0 ошибок; lint — 0 ошибок, 138 предупреждений. Последующий QA build34 (`1277e22c45664a42058d33466c8e85915f7cf8362971bf4230fe5467d8cc939f`) исправляет только тестовый обработчик Predictive Back; основной APK не менялся.

| Группа инструментальных проверок | Android 13 | 14 | 15 | 16 | 17 |
|---|---|---|---|---|---|
| Сопряжение: действия уведомления, устаревшие попытки, отключённые каналы | PASS | PASS | PASS | PASS | PASS |
| Surface → GL → MediaCodec: исходный PTS, задержанный кадр, FPS gate | PASS | PASS | PASS | PASS | PASS |
| Аппаратный ввод: два дочерних окна, rotary/OK, общая последовательность Back/Home | PASS | PASS | PASS | PASS | PASS |
| Настоящий каталог: прокрутка, рамка, запуск, одиночный Back в дочернем окне, отказ старому callback | PASS | PASS | PASS | PASS | PASS |
| Внешняя панель: Binder callback, Настройки, диалог панели, Back/rotary и устаревший диалог | PASS | PASS | PASS | PASS | PASS |
| MediaSession → JPEG → MEDIA_INFO для USB/TCP6 | PASS | PASS | PASS | PASS | PASS |
| Отключение беспроводного режима: закрытие listener/каналов без повторного запуска | PASS | PASS | PASS | PASS | PASS |

Четыре не затронутые последующими изменениями группы проверены на main26. Три группы ввода/каталога/панели повторены на main33, QA33–34; каталог на всех пяти версиях дополнительно проверен QA34 с публичным Predictive Back callback. Это 35 успешных сочетаний версии/группы, а не подтверждение всех аппаратных возможностей автомобиля. Точные исходные файлы и контрольные суммы независимо проверены в `artifacts/runtime-qa/0.6.0-audit/matrix-main33-qa34.json`.

Отдельная сравнительная проверка API33 показала: после старой raw-инъекции в нефокусируемого родителя за 2500 мс не зарегистрирован Back в дочерней Activity, её задача остаётся живой. Новый путь через зафиксированный callback собственного host достигает дочерней Activity с тем же тестовым обработчиком. Исходный timeout старого `onKeyUp`-маркера сам по себе не считается доказательством потери события: Android17 использует Predictive Back, это исправлено в QA.

Эта контрольная точка сохранена до новой обязательной работы над VDM. Независимая блокировка Android17 здесь ещё не реализована; её отдельная проверка должна подтвердить PIN/keyguard телефона, новые кадры и касания на изолированном дисплее. Комплект не считается окончательно готовым к публикации.
