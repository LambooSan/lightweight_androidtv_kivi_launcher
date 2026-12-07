# KIVI 32FR55WU — проверенные факты о прошивке

Только наблюдения на реальном ТВ (ADB, read-only) и выводы из чтения стоковых APK.
Проприетарный код и APK в репозиторий не кладутся.

Дата проверки: 2026-12-08.

## Общее

- `logd` не запущен: `logcat` не работает (`failed to get the readable 'main' log size`).
  Для отладки — `dumpsys`, `uiautomator dump`, `run-as` для debug-сборки.
- Отключены пакеты: `com.kivi.launcher`, `com.wezom.kivilauncher`, `com.realtek.dtv`, `com.realtek.tv.atv`
  (на этом экземпляре ТВ — отключены пользователем/прошивкой, сами не включаем).
- Активен Accessibility-сервис стокового лаунчера
  `com.kivi.launcher_v2/.services.WindowChangeDetectingService` — только отслеживает
  активное приложение (`TYPE_WINDOW_STATE_CHANGED`), клавиши не перехватывает.

## Входы (TIF)

| inputId | hdmi_port / тип |
|---|---|
| `com.realtek.tv.hdmitvinput/.HDMITvInputService/HW151519232` | HDMI, port 0 |
| `com.realtek.tv.hdmitvinput/.HDMITvInputService/HW151519488` | HDMI, port 1 |
| `com.realtek.tv.hdmitvinput/.HDMITvInputService/HW151519744` | HDMI, port 2 |
| `com.realtek.tv.avtvinput/.AVTvInputService/HW50593792` | AV |
| `com.realtek.tv.vgatvinput/.VGATvInputService/HW117899264` | VGA |
| `com.realtek.tv.ypptvinput/.YPPTvInputService/HW101056512` | YPbPr |

- `getInputState()` для всех HDMI вернул `2` (DISCONNECTED) при подключённом устройстве
  на HDMI 2 — **сигнал по TIF на этой прошивке ненадёжен** [требует повторной проверки].
- Соответствие `port 1` ↔ разъём «HDMI 2» — вероятно, не подтверждено.

## Переключение входа

- **Работает:** `ACTION_VIEW` + `TvContract.buildChannelUriForPassthroughInput(id)` + `setPackage("com.android.tv")`.
  Проверено: открывается `com.android.tv/.MainActivity`, создаётся TIF-сессия на выбранном входе,
  `Settings.Global com.android.tv_current_input_id` меняется.
- **Не работает без `setPackage`:** неявный intent показывает системный выбор приложения
  («Live TV» / «Сохранить как»), вход не переключается.
- LiveTV (`/system/priv-app/LiveTv`, uid system) при обработке passthrough сам записывает текущий вход
  в `Settings.Global com.android.tv_current_input_id`, `..._type` и `persist.sys.current_input`.

## Изображение и звук (Realtek API)

- API: классы `com.realtek.tv.Tv`, `PQ` (изображение), `AQ` (звук), `SystemControl` из
  `/system/framework/rtk-framework.jar`. Библиотека в `BOOTCLASSPATH`, т.е. классы видны любому приложению.
  Почти все методы — `native` (`librtk_tvsystem_jni.so` → `librtk_tvsystem.so` → Binder-сервис `rtk.tvservice`,
  интерфейс `com.realtek.ITvService`).
- `PQ` содержит: `get/setBacklight`, `Brightness`, `Contrast`, `Saturation`, `Sharpness`, `Hue`,
  `PictureMode`, `ColorTemp`, `Aspect`, `NR`, `Gamma`, `enableGameMode`, `enableDynamicBL` (сигнатуры; поведение не проверялось).
- **Обычному приложению недоступно.** Проверено `run-as com.tvlauncher service check` (контекст `untrusted_app`):
  `tvmanager`, `rtk.tvservice`, `rtk.audioservice`, `rtk.vscservice` — `not found`; из `shell` — `found`.
  SELinux-метки: `tvmanager_service`, `tvservice_service`, `audioservice_service`. Режим Enforcing.
  Стоковые приложения, которые этим пользуются (`com.android.tv`, `com.android.tv.settings`,
  `com.kivi.launcher_v2`, `com.wezom.kiviremoteserver`), работают с `sharedUserId=android.uid.system`
  (платформенная подпись KIVI) — повторить это нельзя.
- Экспортированные сервисы `com.wezom.kiviremoteserver` (`DelegatePlatformsService`, `RemoteMessengerService`)
  умеют только переключать вход, обрабатывать кнопки TV/Media и управлять плеером — изображения/звука там нет.

## Стоковые экраны настроек (exported, без permission)

| Action | Activity | Состояние |
|---|---|---|
| `com.realtek.tv.settings.Sound.SoundAction` | `com.android.tv.settings/com.realtek.tv.settings.Sound.SoundActivity` | резолвится |
| `com.realtek.tv.settings.Picture.PictureAction` | `com.android.tv.settings/com.realtek.tv.settings.Picture.PictureActivity` | резолвится, но её пункты шлют `com.realtek.tv.actionmenu.picture.PictureAdjustAction` / `...screen.ScreenAction`, у которых **нет обработчика** на этой прошивке |

- Похоже, реальное меню изображения — `QuickSetupMainFragment` (Hikeen) внутри LiveTV `MainActivity`.
  `MainActivity.handleIntent` принимает extra `keycode` и вызывает `onKeyUp(keycode)` [какая клавиша открывает меню — не проверено].

## LiveTV

- `com.android.tv.TvActivity` (LAUNCHER / LEANBACK_LAUNCHER) **отключён** →
  `getLeanbackLaunchIntentForPackage("com.android.tv")` возвращает null.
  `TvActivity` лишь запускает `MainActivity` с extra `from_launcher=true`; явный запуск
  `com.android.tv/.MainActivity` с этим extra работает (проверено).
- Кнопка Source (`KEYCODE_TV_INPUT`, 178) обрабатывается глобально прошивкой:
  `com.android.tv/.receiver.GlobalKeyReceiver` (`android.intent.action.GLOBAL_BUTTON`)
  открывает собственный выбор источника LiveTV. Кнопка TV (170) пересылается в
  `com.wezom.kiviremoteserver`. → Перехват этих кнопок нашим сервисом даст двойное срабатывание.
