# KIVI TV Launcher — дизайн (черновик)

Статус: **черновик**, основан на анализе репозитория (v1.6.3) и правилах `kivi-tv.md`.
Всё, что касается проприетарных API Realtek/KIVI, помечено как **[не проверено]** до завершения Фазы 0.

---

## 1. Что есть сейчас

| Аспект | Текущее состояние |
|---|---|
| Структура | Один Gradle-модуль `app`, один пакет `com.tvlauncher`, ~2.7k строк Kotlin |
| UI | Classic Views: `ConstraintLayout` + `RecyclerView` (сетка 5 колонок, до 14 приложений + «+»), диалоги — `AlertDialog` |
| Зависимости | appcompat, core-ktx, recyclerview, constraintlayout; WorkManager только во flavor `github` |
| SDK | `minSdk 21`, `targetSdk 34` — API 25 поддерживается без изменений |
| Хранилище | `SharedPreferences` (`launcher_settings` и др.), без БД |
| Потоки | Голые `Thread {}` + `runOnUiThread`; корутин нет |
| Системная интеграция | `TvHomeOverrideService` (Accessibility: перехват только `KEYCODE_HOME` + детект окна стокового лаунчера), `RamOptimizationHelper` (`killBackgroundProcesses` для системных HOME-приложений) |
| Flavors | `github` (автообновление), `fdroid` (без обновлений) |
| Память | ~30–40 MB PSS на главном экране (release) |

### Проблемы форка, которые нужно решить до первой сборки для KIVI

1. **Автообновление тянет upstream.** `AppUpdateManager` смотрит в `wiiguy/lightweight_androidtv_launcher/releases/latest`, `applicationId = com.tvlauncher` совпадает с upstream. Форк либо будет заменён апстримом, либо получит ошибку подписи. → сменить `applicationId` (например `com.tvlauncher.kivi`) и URL релизов, либо собирать только `fdroid`-flavor.
2. **RAM killer затронет стоковый лаунчер KIVI.** Динамический поиск в `RamOptimizationHelper.pickTargets` найдёт `com.kivi.launcher*` / `com.wezom.kivilauncher` как системные HOME-приложения. Неизвестно, не обслуживают ли они кнопку Source/Menu или фоновые сервисы. Опция выключена по умолчанию — оставить так и проверить на железе прежде чем рекомендовать.
3. **`MainActivity` уже 611 строк.** Новый TV-функционал — в отдельных классах; в `MainActivity` только точки входа (кнопки + обработка клавиш).
4. Строки только на английском — для KIVI нужны `values-uk` / `values-ru`.

---

## 2. Архитектура

Без новых Gradle-модулей. Новый подпакет `com.tvlauncher.tv`:

```text
com.tvlauncher.tv
├── core/
│   ├── TvPlatform.kt          // интерфейс платформы: name, capabilities, контроллеры (nullable)
│   ├── TvCapabilities.kt      // неизменяемый снимок возможностей
│   ├── TvPlatforms.kt         // детектор + lazy-кэш (единственная точка входа для UI)
│   ├── InputController.kt     // источники: список, состояние сигнала, переключение
│   ├── PictureController.kt   // параметры изображения (диапазоны с устройства)
│   ├── AudioController.kt     // громкость/mute + EQ при наличии
│   ├── TvSource.kt            // модель источника
│   ├── TvParam.kt             // модель параметра (id, min, max, step, value, options)
│   └── TvExecutor.kt          // один HandlerThread "tv-io" для всех hardware-вызовов
├── generic/
│   ├── GenericTvPlatform.kt
│   ├── TifInputController.kt  // TvInputManager + passthrough URI
│   └── SystemAudioController.kt // AudioManager
├── realtek/
│   ├── RealtekTvPlatform.kt
│   ├── RtkServices.kt         // получение binder'ов, linkToDeath, переподключение
│   ├── RtkPictureController.kt   // [не проверено] после Фазы 0
│   └── RtkAudioController.kt     // [не проверено] после Фазы 0
├── kivi/
│   └── KiviTvPlatform.kt      // надстройка над Realtek: ярлыки HDMI, стоковые экраны
└── ui/
    ├── TvPanelActivity.kt     // полупрозрачная боковая панель (источники / быстрые настройки)
    ├── TvSettingsActivity.kt  // полноэкранные настройки ТВ
    ├── DiagnosticsActivity.kt
    └── rows/                  // SliderRowView, ChoiceRowView, ActionRowView + адаптер
```

`PowerController` и `RemoteController` из примера в `kivi-tv.md` **не создаются**, пока у них нет реальной задачи (правило §5 «без абстракций без цели»). Обработка пульта — это `KeyBindingStore` + `KeyActionRunner` в `ui/` (см. §3.1), а не контроллер.

### 2.1 Контракты

```kotlin
interface TvPlatform {
    val id: String                          // "generic" | "realtek" | "kivi"
    val capabilities: TvCapabilities
    val inputs: InputController?            // null → раздел скрыт
    val picture: PictureController?
    val audio: AudioController?
    fun release()
}

interface InputController {
    fun sources(): List<TvSource>                       // вызывать на tv-io
    fun currentSourceId(): String?                      // null, если платформа не умеет
    fun switchTo(context: Context, source: TvSource)    // старт Activity — main thread
    fun returnToSmartTv(context: Context)
    fun observe(listener: (List<TvSource>) -> Unit): Closeable  // TvInputCallback, без polling
}

data class TvSource(
    val id: String,               // TvInputInfo.id
    val type: Type,               // HDMI, AV, VGA, YPBPR, ATV, DTV, OTHER
    val label: CharSequence,      // loadCustomLabel ?: loadLabel
    val signal: Signal,           // CONNECTED / STANDBY / DISCONNECTED / UNKNOWN
    val passthrough: Boolean
)

interface PictureController {
    fun params(): List<TvParam>                // только реально прочитанные с устройства
    fun set(id: String, value: Int)            // через RateLimitedWriter
    val isSourceSpecific: Boolean?             // null = не выяснено
}
```

### 2.2 Определение платформы

```text
TvPlatforms.get(context)  (lazy, на tv-io, первый вызов — не в onCreate лаунчера)
  ├─ KiviTvPlatform.probe()     ro.product.custom / пакеты com.kivi.* / com.wezom.*  + Realtek-проба
  ├─ RealtekTvPlatform.probe()  ro.board.platform startsWith "rtd" + ServiceManager.checkService("rtk.tvservice"|"tvmanager")
  └─ GenericTvPlatform          всегда успешна (TIF + AudioManager)
```

- Каждая проба в `try/catch(Throwable)`; любой сбой → переход к следующей. Лаунчер стартует без TV-слоя вообще.
- Модель устройства — только вспомогательный признак, решают наличие пакетов, сервисов и классов.
- Результат кэшируется в памяти; сериализуемая часть (`TvCapabilities`) — в `SharedPreferences` с ключом `Build.FINGERPRINT` + `versionCode` пакетов `com.android.tv` и `com.realtek.tv.*`, чтобы не пробовать binder'ы на каждом холодном старте.
- `onTrimMemory(UI_HIDDEN)` → `platform.release()` (отписка от callback'ов, сброс binder-прокси).

### 2.3 Доступ к Realtek API (принцип)

Порядок по §14: публичные API → экспортированные системные Activity → проверенные OEM API.

Для OEM API **не пишем свои AIDL и не используем номера транзакций**. Если Фаза 0 подтвердит, что `android.app.ITvManager` / `com.realtek.ITvService` лежат в bootclasspath (или в shared library, подключаемой через `<uses-library android:required="false">`), то используем **собственный прокси прошивки**:

```kotlin
val binder = ServiceManager.getService("tvmanager")          // через reflection
val proxy  = Class.forName("android.app.ITvManager\$Stub")
                 .getMethod("asInterface", IBinder::class.java)
                 .invoke(null, binder)
// методы вызываются по именам, подтверждённым в JADX; результат кэшируется как Method
```

На API 25 ограничений hidden API нет, так что reflection работает; номера транзакций берутся из классов самой прошивки, мы их не угадываем. Обёртка `RtkServices` отвечает за `linkToDeath`, ленивое переподключение и превращение любых исключений (включая `SecurityException`) в «функция недоступна».

Если сервис требует `signature`/`privileged` разрешение — функция помечается недоступной, а UI предлагает fallback: открыть стоковый экран настроек (экспортированная Activity, найденная в Фазе 0).

### 2.4 Потоки и производительность

- Один `HandlerThread("tv-io")`, создаётся лениво, останавливается в `release()`. Никаких сервисов, wake lock'ов и polling.
- Состояние сигнала — только через `TvInputManager.TvInputCallback.onInputStateChanged`.
- Запись параметров изображения/звука — `RateLimitedWriter`: последнее значение, не чаще 1 раза в ~120 мс + финальная запись при отпускании клавиши.
- TV-слой не грузится при открытии главного экрана: детект запускается после первого кадра (`appSlots.post {}`) только если на экране есть TV-плитки, иначе — по первому обращению.
- Цель: +≤3 MB PSS к текущим 30–40 MB в покое. Замер `dumpsys meminfo com.tvlauncher...` до/после каждой фазы.

---

## 3. Пульт

Таблица Linux-кодов из `kivi-tv.md` — это **scan/key-коды ядра, не Android KeyEvent**. Ожидаемое соответствие (через `IR_hikeen.kl`), **[не проверено]**:

| Linux | Ожидаемый Android KeyEvent | Действие в лаунчере |
|---|---|---|
| 102 KEY_HOME | `KEYCODE_HOME` (3) | системное, не трогаем |
| 158 KEY_BACK | `KEYCODE_BACK` (4) | закрыть панель / вернуть фокус |
| 139 KEY_MENU | `KEYCODE_MENU` (82) | открыть быстрые настройки ТВ |
| 377 KEY_TV | `KEYCODE_TV` (170) | открыть LiveTV / последний ТВ-источник |
| 226 KEY_MEDIA | ? | не обрабатываем до проверки |
| — (Source) | `KEYCODE_TV_INPUT` (178) ? | открыть панель источников |
| 801, 696 | ? vendor | не обрабатываем |

Реализация:
- **Внутри лаунчера** — `MainActivity.onKeyDown` делегирует в `KeyBindings.handle(activity, keyCode)`; обрабатываются только коды из подтверждённой таблицы. Всё остальное → `super`.
- **Поверх других приложений (LiveTV/HDMI)** — только через уже существующий `TvHomeOverrideService` (`FLAG_REQUEST_FILTER_KEY_EVENTS` уже выставлен), отдельной опцией «Перехват кнопки Source», выключенной по умолчанию, и только после проверки, что стоковая прошивка не обрабатывает эту кнопку сама (иначе будет двойное срабатывание).

### 3.1 Пользовательские назначения кнопок

Пользователь может назначить свои действия на кнопки пульта. Без root и без правки `/system/usr/keylayout/*.kl` (запрещено §14, к тому же стирается обновлением прошивки).

**Два уровня работы:**

| Уровень | Механизм | Когда работает |
|---|---|---|
| Внутри лаунчера | `onKeyDown` в наших Activity | всегда, без настроек |
| Поверх приложений | `TvHomeOverrideService.onKeyEvent` (`canRequestFilterKeyEvents` уже включён) | переключатель «Свои кнопки поверх приложений» (выкл. по умолчанию) + включённый Accessibility-сервис |

**Модель:**

```kotlin
data class KeyBinding(
    val keyCode: Int,          // KeyEvent.keyCode; может быть KEYCODE_UNKNOWN
    val scanCode: Int,         // KeyEvent.scanCode — для vendor-кнопок без Android-кода [не проверено]
    val press: Press,          // SHORT | LONG
    val action: KeyAction
)

sealed class KeyAction {
    data class LaunchApp(val appId: String)        // формат AppIdentifier (приложение или ярлык)
    object OpenSources
    data class SwitchSource(val inputId: String)   // TvInputInfo.id, а не номер порта
    object OpenQuickSettings
    object LiveTv
    object Home
    object PassThrough                              // явное «не трогать»
}
```

- Совпадение: сначала `keyCode`+`scanCode`, затем только `keyCode`; для `KEYCODE_UNKNOWN` — только `scanCode`.
- Хранение: `SharedPreferences` (`key_bindings`), одна строка на правило, формат как у `AppIdentifier`. Без БД.
- Компоненты: `KeyBindingStore` (чтение/запись, кэш в памяти), `KeyActionRunner` (выполнение действия, общий для Activity и сервиса). Новых процессов и сервисов нет.

**Обработка в сервисе:**

1. Нет правила для кнопки → `return false` (событие идёт дальше без задержки).
2. Правило только SHORT → выполнить на `ACTION_UP`, вернуть `true` для DOWN и UP.
3. Есть правило LONG → событие придерживается: на DOWN таймер 600 мс; сработал — LONG-действие, UP раньше — SHORT-действие. Вернуть «съеденное» нажатие приложению сервис не может (на API 25 у него нет инъекции клавиш), поэтому в UI долгое нажатие назначается только вместе с коротким.
4. `pauseOverrideFor()` уважается так же, как для Home: в системных настройках и установщике назначения не работают.

**Защита от потери управления:**

- D-pad, OK/Enter, Back не переназначаются (кнопки в режиме записи отклоняются с подсказкой).
- Home можно назначить только на «Домой (этот лаунчер)» — это уже делает существующая опция.
- «Сбросить все назначения» в настройках; переключатель «поверх приложений» выключается вместе с Accessibility-сервисом.
- Если `TvInputInfo` из `SwitchSource` пропал — действие показывает панель источников вместо ошибки.

**Риски [проверить на ТВ]:**

- Прошивка может обрабатывать часть кнопок (Power, возможно Source/Menu/TV) в `interceptKeyBeforeQueueing` до Accessibility — такие кнопки нельзя переназначить или будет двойное срабатывание. Экран диагностики показывает, доходит ли кнопка до сервиса.
- Дойдут ли vendor-кнопки 801/696 с `KEYCODE_UNKNOWN` до приложений — неизвестно.

---

## 4. UI

Визуальный язык не меняется: тёмный фон `bg_main`, «стеклянные» карточки `bg_card`, белая рамка 2.5dp на фокусе, акцент `#6366F1`. Все размеры в `dp`/`sp` — масштабируется на 720p/1080p. Никаких анимаций, кроме стандартных переходов фокуса. Без Leanback.

### 4.1 Главный экран

Добавляется строка TV-плиток под сеткой приложений. Если платформа ничего не умеет (generic без TIF) — строка скрыта, экран как раньше.

```text
┌──────────────────────────────────────────────────────────────────────────┐
│ 21:40                                               [🖼] [⚙]             │
│ понедельник, 7 декабря                                                   │
│                                                                          │
│  ┌──────┐  ┌──────┐  ┌──────┐  ┌──────┐  ┌──────┐                        │
│  │ YT   │  │ Kodi │  │ Web  │  │ IPTV │  │ Set. │                        │  ← существующая
│  └──────┘  └──────┘  └──────┘  └──────┘  └──────┘                        │    сетка 5×N
│  ┌──────┐  ┌──────┐  ┌──────┐                                            │
│  │ ...  │  │ ...  │  │  +   │                                            │
│  └──────┘  └──────┘  └──────┘                                            │
│                                                                          │
│  ┌──────────────┐ ┌──────────────┐ ┌──────────────┐ ┌──────────────┐     │
│  │ ⎆ Источник   │ │ ▣ Изображение│ │ ♪ Звук       │ │ 📺 Live TV   │     │  ← TV-ряд
│  │ HDMI 2  ●    │ │ Стандарт     │ │ 35 %         │ │              │     │    (высота ~72dp)
│  └──────────────┘ └──────────────┘ └──────────────┘ └──────────────┘     │
│                                                               [ⓘ About] │
└──────────────────────────────────────────────────────────────────────────┘
```

- Плитка «Источник» показывает последний выбранный вход и точку сигнала (зелёная — сигнал есть, серая — нет/неизвестно).
- Плитки «Изображение»/«Звук» видны только если соответствующий контроллер не `null`.
- Фокус при старте — как сейчас (последний фокус в сетке). D-pad Down из последней строки сетки → TV-ряд; Up из TV-ряда → обратно в сетку; Up из первой строки сетки → кнопки в шапке.
- Сетка приложений — `RecyclerView` с `match_parent` по высоте, поэтому её нужно ограничить (`layout_constraintBottom_toTopOf` TV-ряда), иначе ряд уйдёт за экран при 3 строках приложений.
- Реализация: горизонтальный `LinearLayout` с 4 статическими View в `activity_main.xml` (без второго RecyclerView).

### 4.2 Панель источников (`TvPanelActivity`, режим SOURCES)

Полупрозрачная Activity (`Theme.Translucent.NoTitleBar`), панель справа ~360dp. Открывается плиткой, кнопкой Source в лаунчере и (опционально) из Accessibility-сервиса поверх LiveTV.

```text
                                   ┌─────────────────────────────┐
                                   │  Источник сигнала           │
                                   │                             │
                                   │ ▸ Smart TV             ✓    │  ← фокус
                                   │   HDMI 1               ●    │
                                   │   HDMI 2 (ARC)         ●    │
                                   │   HDMI 3               ○    │
                                   │   AV                   ○    │
                                   │   Антенна (ATV)        —    │  ← пакет отключён:
                                   │                             │    показан неактивным
                                   │  ● сигнал  ○ нет сигнала    │    или скрыт
                                   └─────────────────────────────┘
```

- Список строится из `InputController.sources()`; HDMI сортируются по номеру из `TvInputInfo`/`HdmiDeviceInfo`, а не по hardware ID. Подписи HDMI 1/2/3 — только после проверки соответствия физическим разъёмам; до этого — `loadLabel()` от системы.
- OK → `switchTo()`: `Intent(ACTION_VIEW, TvContract.buildChannelUriForPassthroughInput(id))` → LiveTV. «Smart TV» → `returnToSmartTv()` = запуск `MainActivity` (HOME).
- Сигнал обновляется по `TvInputCallback` пока панель открыта; при закрытии — отписка.
- ATV/DTV при отключённом пакете не включаются автоматически (§7).

### 4.3 Быстрые настройки (`TvPanelActivity`, режим QUICK)

Та же боковая панель, кнопка Menu. Нужна прежде всего поверх HDMI — параметры могут зависеть от источника.

```text
                                   ┌─────────────────────────────┐
                                   │  Изображение · HDMI 2       │
                                   │                             │
                                   │ Режим          ◂ Кино ▸     │
                                   │ Подсветка      ████████░ 80 │  ← ◂/▸ меняют на step
                                   │ Яркость        █████░░░░ 50 │
                                   │ Контраст       ██████░░░ 60 │
                                   │ ─────────────────────────── │
                                   │ Звук           ◂ Стандарт ▸ │
                                   │ Громкость      ████░░░░░ 35 │
                                   │                             │
                                   │ Все настройки…           ›  │
                                   └─────────────────────────────┘
```

### 4.4 Настройки ТВ (`TvSettingsActivity`)

Две колонки: категории слева, строки справа. Вход — кнопка ⚙ (долгое нажатие/меню) или «Все настройки…».

```text
┌──────────────────────┬───────────────────────────────────────────────────┐
│  Настройки ТВ        │  Изображение                                      │
│                      │                                                   │
│ ▸ Изображение        │  Режим изображения          ◂ Стандарт ▸          │
│   Звук               │  Подсветка                  ████████░░  80        │
│   Источники          │  Яркость                    █████░░░░░  50        │
│   Клавиатура         │  Контраст                   ██████░░░░  60        │
│   Система Android  › │  Насыщенность               █████░░░░░  50        │
│   Диагностика        │  Резкость                   ███░░░░░░░  10  (0–20)│
│                      │  Цветовая температура       ◂ Нормальная ▸        │
│                      │  Формат                     ◂ 16:9 ▸              │
│                      │                                                   │
│                      │  Сбросить к значениям режима                      │
└──────────────────────┴───────────────────────────────────────────────────┘
```

- Типы строк: `SliderRow` (◂/▸ = step, удержание ускоряет, OK — ничего/подтверждение), `ChoiceRow` (◂/▸ циклически, OK — список), `ActionRow` (открывает системную/стоковую Activity), `InfoRow`.
- Диапазон показывается, если он не 0–100.
- Строки, которые платформа не прочитала, не отображаются (не «заглушки»).
- «Клавиатура» → `Settings.ACTION_INPUT_METHOD_SETTINGS`; IME не меняется автоматически.
- «Система Android» → существующий `openAndroidSettings()`.
- Back из правой колонки → фокус на категорию; Back из категорий → выход с восстановлением фокуса на вызвавшей плитке.

### 4.5 Диагностика (`DiagnosticsActivity`)

Только чтение, вход из «Настройки ТВ» → «Диагностика» (или долгое OK на About). Нужна в первую очередь для Фаз 0–1 на реальном ТВ.

- Платформа: выбранный `TvPlatform.id`, ключевые `ro.*` свойства.
- Сервисы: `tvmanager`, `rtk.tvservice`, `rtk.audioservice` — найден / нет / SecurityException.
- Источники TIF: id, тип, label, hardware/HDMI port, состояние, passthrough.
- Тест пульта: последний `keyCode`, `scanCode`, `KeyEvent.keyCodeToString`, `deviceName`.
- Кнопка «Скопировать отчёт» → текст в лог (`Log.i`) для `adb logcat`.

---

## 5. Разрешения

| Разрешение | Зачем | Тип |
|---|---|---|
| (нет новых) `TvInputManager.getTvInputList/getInputState` | список и сигнал | обычное приложение |
| `MODIFY_AUDIO_SETTINGS` | mute/громкость, если понадобится | normal |
| `com.android.providers.tv.permission.READ_EPG_DATA` | **не нужно** для passthrough | — |
| Realtek-специфичные | выяснить в Фазе 0 | вероятно signature → только fallback |

Root, перемаркировка SELinux, установка в `/system/priv-app` — не планируются; любые привилегированные шаги — отдельное согласование (§14).

---

## 6. План по фазам

**Фаза 0 — исследование (read-only, вне `app/src`).**
`adb pull` `/system/framework`, `/system/priv-app/LiveTv`, стоковые лаунчеры, `/system/usr/keylayout/*.kl`; JADX/apktool. Результат — `docs/firmware/` с описанием сигнатур и разрешений (без проприетарного кода, артефакты в `.gitignore`). Вопросы, на которые надо ответить:
- Где классы `android.app.ITvManager`, `com.realtek.ITvService`: bootclasspath, shared library или внутри APK?
- Какие разрешения проверяют методы picture/audio (`enforceCallingPermission`, UID-проверки)?
- Как стоковый KIVI-лаунчер переключает источники (passthrough URI LiveTV или прямой вызов Realtek)?
- Какие экспортированные Activity есть у стоковых настроек изображения/звука (fallback)?
- Маппинг `IR_hikeen.kl` для Source/Menu/TV/Media и кодов 801/696.
- Обрабатывает ли прошивка кнопку Source глобально, без стокового лаунчера?

**Фаза 1 — фундамент + источники (generic).** _Статус: код написан (ветка `feature/kivi-tv-phase1`), на ТВ не проверялся. Сделано: `tv/core`, `tv/generic` (TIF), `TvPanelActivity` (только режим источников), `DiagnosticsActivity` (вход — долгое нажатие на About), плитки «Источник» и «Live TV» под сеткой, `KEYCODE_TV_INPUT`/`KEYCODE_TV` внутри лаунчера. Не сделано: кэш возможностей по fingerprint, смена `applicationId`/апдейтера, плитки Изображение/Звук (ждут Фаз 2–3)._ Пакет `tv/core` + `generic`, детект, `DiagnosticsActivity`, `TifInputController`, панель источников, TV-ряд на главном экране, клавиши внутри лаунчера. Смена `applicationId`/апдейтера. Проверка на 32FR55WU: переключение HDMI 1–3, возврат в Smart TV, отсутствие влияния на IPTV.

> **Итог Фазы 0 (2026-12-08):** Realtek API изображения/звука (`rtk.tvservice`) скрыт SELinux от
> обычных приложений (см. `docs/firmware/kivi-32FR55WU.md`). Фазы 2–3 в исходном виде невыполнимы без
> платформенной подписи KIVI. Изображение и звук настраиваются штатно: кнопка Menu на пульте в LiveTV.
> Плитка «Меню ТВ» (`com.android.tv/.MainActivity` + extra `keycode=KEYCODE_MENU`) работала, но
> всегда переключала на последний вход LiveTV — убрана по решению владельца (2026-12-08).

**Фаза 2 — звук.** Generic громкость/mute; затем Realtek EQ/баланс/режимы — только подтверждённые методы.

**Фаза 3 — изображение.** `RtkPictureController` через прокси прошивки, чтение реальных диапазонов, `RateLimitedWriter`, выяснение глобальности/зависимости от источника. Fallback — стоковая Activity.

**Фаза 4 — глобальные клавиши.** Пользовательские назначения кнопок (§3.1), включая Source/Menu поверх LiveTV, через `TvHomeOverrideService`.
_Статус: код написан, на ТВ не проверялся. `tv/keys/` (`KeyBinding`, `KeyBindingStore`, `KeyPressTracker`, `KeyActionRunner`), экран `RemoteKeysActivity` (вход — About → «Кнопки пульта»). Отличия от §3.1: действие «Быстрые настройки» убрано (их нет, см. итог Фазы 0), добавлено «Ничего не делать»; кнопки, которые прошивка забирает глобально (TV 170), записать в диалоге нельзя — `GlobalKeyManager` не отдаёт их окну._ Проверка, что пауза LiveTV под полупрозрачной панелью не рвёт сессию HDMI.

**Фаза 5 — локализация и полировка.** `values-uk`, `values-ru`, замеры памяти и времени старта, README.
_Статус: `values-ru` и `values-uk` сделаны (все строки); `applicationId` → `com.tvlauncher.kivi`, название «KIVI TV Launcher»; README переписан под форк. Осталось: замеры release-сборки и времени старта._

Замер на KIVI 32FR55WU, 2026-12-08, **debug**-сборка `com.tvlauncher` (до переименования), `dumpsys meminfo`, TOTAL PSS:

| Состояние | PSS |
|---|---|
| Главный экран с плитками ТВ, через 12 с после Home | ~28,0 МБ (Java 2,9 · Native 4,2 · Code 9,9) |
| Открыта панель источников (по назначенной кнопке 315) | ~29,0 МБ |
| После закрытия панели | ~29,0 МБ |
| Для сравнения: LiveTV `com.android.tv` / `kiviremoteserver` / IPTV | 28,2 / 42,4 / 178,7 МБ |

Пока на экране другое приложение, система выгружает процесс лаунчера полностью (наблюдалось при IPTV).
Release-сборка (R8) должна быть легче; оригинал заявляет 25–40 МБ для release.

---

## 7. Риски и открытые вопросы

- Сервисы Realtek могут требовать системную подпись → изображение/звук останутся через стоковые экраны. Это приемлемо и не должно ломать остальное.
- Полупрозрачная Activity над LiveTV вызывает `onPause` LiveTV — нужно проверить, не останавливает ли она воспроизведение HDMI.
- Убийство стокового KIVI-лаунчера может отключить обработку кнопок прошивкой.
- Hardware ID HDMI (`151519232…`) могут не совпадать с маркировкой портов — подписи только после проверки.
- Без зависимостей на корутины: используем `HandlerThread` + callback, как и остальной код.
