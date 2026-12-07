# Project Rules — KIVI TV Launcher

## 1. Project Overview

This project is a fork of `wiiguy/lightweight_androidtv_launcher`, extended to provide native television management functionality for KIVI Smart TVs.

The primary objective is to replace the proprietary KIVI launcher without losing essential television functionality.

The project must remain lightweight, responsive, maintainable, and compatible with resource-constrained Android TV devices.

## 2. Target Hardware

Primary reference device:

| Property | Value |
|---|---|
| Manufacturer | KIVI |
| Model | 32FR55WU |
| Platform | Realtek RTD284x |
| Device type | RTK2831 |
| Board | rtd284x_tv001 |
| Android | 7.1.1 |
| Android API | 25 |
| Architecture | armeabi-v7a |
| CPU | Quad-core Cortex-A53 |
| RAM | 1 GB |
| Kernel | Linux 4.4.3+ |
| Firmware | userdebug |
| SELinux | Enforcing |
| Root ADB | Available |
| ADB endpoint | 10.11.2.128:5555 |

The ADB endpoint is intended for development and testing only. Never hardcode it into the application.

## 3. General Development Rules

- Analyze the existing repository before introducing architectural changes.
- Preserve existing launcher functionality.
- Follow the existing project language, coding conventions, and architecture.
- Prefer incremental improvements over complete rewrites.
- Maintain compatibility with Android API 25.
- Maintain compatibility with ARMv7 devices.
- Do not increase the minimum SDK without explicit approval.
- Do not introduce unnecessary dependencies.
- Do not introduce heavy UI frameworks.
- Do not introduce analytics, advertisements, telemetry, or cloud dependencies.
- Do not remove existing functionality without explicit approval.
- Do not modify unrelated source files.
- Do not replace working implementations with speculative alternatives.

## 4. Performance Requirements

The primary target device has only 1 GB of RAM.

Memory consumption and responsiveness are critical requirements.

- Minimize application startup time.
- Minimize idle memory consumption.
- Avoid unnecessary background services.
- Avoid permanent wake locks.
- Avoid unnecessary polling.
- Prefer event-driven implementations.
- Avoid loading large resources into memory.
- Cache hardware capabilities where appropriate.
- Release unused resources and listeners.
- Never execute blocking hardware operations on the UI thread.
- Do not introduce additional processes unless technically necessary.
- Measure performance before and after significant changes.

The launcher must not noticeably degrade IPTV playback or hardware video decoding.

## 5. Hardware Abstraction

Keep hardware-specific functionality separate from the generic launcher implementation.

The architecture should support:

- Generic Android TV.
- Realtek-based televisions.
- KIVI-specific firmware extensions.
- Additional hardware platforms in the future.

Suggested logical components:

```text
tv/
├── core/
│   ├── TvController
│   ├── TvCapabilities
│   ├── InputController
│   ├── PictureController
│   ├── AudioController
│   ├── RemoteController
│   └── PowerController
├── generic/
├── realtek/
└── kivi/
```

This structure is illustrative. Adapt it to the existing repository rather than creating unnecessary Gradle modules.

Do not introduce abstractions that have no practical purpose.

## 6. Platform Detection

Detect hardware and firmware capabilities at runtime.

Known reference properties:

```properties
ro.board.platform=rtd284x
ro.boot.hardware=rtd284x
ro.product.board=rtd284x_tv001
ro.product.model=32FR55WU
ro.product.devicetype=RTK2831
ro.product.custom=MTC
```

Rules:

- Do not rely exclusively on the device model.
- Detect available packages, services, and supported APIs.
- Do not assume that all Realtek televisions expose identical APIs.
- Do not assume that all KIVI models use Realtek hardware.
- Unsupported features must be hidden or explicitly marked unavailable.
- Hardware detection failures must not prevent launcher startup.
- Provide a generic Android TV fallback.

## 7. Input Source Management

Implement television input source discovery and switching.

Supported sources may include:

- Smart TV / Android.
- HDMI.
- AV.
- VGA.
- YPbPr.
- ATV.
- DTV.

Use Android `TvInputManager` and `TvInputInfo` where possible.

Discover available inputs dynamically.

Known HDMI inputs on the reference device:

| Port index | Hardware ID |
|---|---|
| 0 | 151519232 |
| 1 | 151519488 |
| 2 | 151519744 |

Known input IDs:

```text
com.realtek.tv.hdmitvinput/.HDMITvInputService/HW151519232
com.realtek.tv.hdmitvinput/.HDMITvInputService/HW151519488
com.realtek.tv.hdmitvinput/.HDMITvInputService/HW151519744
```

Known input packages:

```text
com.realtek.tv.hdmitvinput
com.realtek.tv.avtvinput
com.realtek.tv.vgatvinput
com.realtek.tv.ypptvinput
com.realtek.tv.atv
com.realtek.dtv
```

Known LiveTV application:

```text
Package: com.android.tv
Activity: com.android.tv/.MainActivity
System path: /system/priv-app/LiveTv
```

Implementation rules:

- Prefer standard Android TV Input Framework APIs.
- Investigate passthrough URI support.
- Verify actual input switching on physical hardware.
- Do not hardcode input IDs as the primary implementation.
- Do not assume hardware port indexes match physical HDMI labels.
- Display signal availability where supported.
- Track the currently selected source where supported.
- Provide a reliable return to Smart TV mode.
- Do not automatically enable disabled ATV or DTV packages.
- Do not terminate LiveTV or hardware input services unnecessarily.

## 8. Picture Settings

Implement native television picture controls where supported.

Required functionality:

- Brightness.
- Contrast.
- Backlight.
- Saturation.
- Sharpness.
- Picture mode.

Optional functionality:

- Color temperature.
- Aspect ratio.
- Noise reduction.
- Dynamic contrast.
- Game mode.
- Gamma.

Rules:

- Use verified OEM hardware APIs.
- Distinguish picture brightness from physical backlight brightness.
- Do not use Android window brightness as a replacement for television picture brightness.
- Read actual hardware values before displaying controls.
- Validate supported value ranges.
- Do not assume every parameter uses a 0–100 range.
- Do not write settings continuously without rate limiting.
- Verify whether settings are global or source-specific.
- Preserve existing hardware settings.
- Never expose nonfunctional or simulated controls as working features.
- Never modify factory calibration parameters.

## 9. Audio Settings

Investigate support for:

- Volume.
- Mute.
- Balance.
- Bass.
- Treble.
- Sound modes.
- Audio output selection.
- HDMI ARC.
- S/PDIF.

Prefer standard Android audio APIs where appropriate.

Use proprietary Realtek APIs only for functionality unavailable through standard Android interfaces.

Do not interfere with audio routing, passthrough, or hardware decoding.

## 10. Realtek and KIVI APIs

Known proprietary Binder services:

```text
tvmanager
    android.app.ITvManager

rtk.tvservice
    com.realtek.ITvService

rtk.audioservice
    com.realtek.IAudioService
```

Additional observed services:

```text
rtk.crmservice
rtk.screencapservice
rtk.wovservice
```

These service names are confirmed on the reference firmware.

Their method signatures, permissions, transaction IDs, and behavior must be investigated before implementation.

Rules:

- Never invent proprietary API methods.
- Never guess Binder transaction IDs.
- Never execute undocumented Binder transactions experimentally.
- Never assume API compatibility across firmware versions.
- Inspect original APKs, framework libraries, and AIDL interfaces.
- Document discovered API signatures.
- Document required permissions.
- Handle missing services gracefully.
- Handle Binder disconnection and service restarts.
- Prefer verified interfaces over raw Binder transactions.

## 11. Remote Control

All launcher functionality must be accessible using a physical television remote.

Required navigation:

- D-Pad Up.
- D-Pad Down.
- D-Pad Left.
- D-Pad Right.
- OK / Enter.
- Back.
- Home.

Additional buttons:

- Source / Input.
- Menu.
- TV.
- Media.
- Volume.
- Mute.

Observed Linux input device:

```text
/dev/input/event0
IR_hikeen
```

Observed Linux key codes:

| Code | Event |
|---|---|
| 139 | KEY_MENU |
| 102 | KEY_HOME |
| 158 | KEY_BACK |
| 377 | KEY_TV |
| 226 | KEY_MEDIA |
| 801 | Vendor-specific |
| 696 | Vendor-specific |

Rules:

- Do not confuse Linux scan codes with Android KeyEvent codes.
- Investigate actual Android key layout mappings.
- Do not hardcode unverified button mappings.
- Maintain predictable focus navigation.
- Every interactive element must have a visible focus state.
- Avoid focus traps.
- Restore previous focus after closing dialogs.
- Do not intercept unrelated system keys.
- Preserve standard Home and Back behavior.

Global key handling outside the launcher requires a separately verified system integration mechanism.

Do not assume that a normal launcher Activity can intercept keys while another application is in the foreground.

## 12. Input Method and Keyboard

The launcher must support standard Android Input Method Editors.

Known keyboard-related packages:

```text
com.google.android.inputmethod.latin
com.hikeen.keyboardplate
com.wezom.kiviremoteserver
```

Known KIVI IME component:

```text
com.wezom.kiviremoteserver/.service.ExecutorServiceIME
```

The actual keyboard UI implementation of this component has not yet been verified.

Rules:

- Preserve compatibility with external IME applications.
- Do not require touchscreen interaction.
- Do not force a particular keyboard.
- Do not automatically change the default IME.
- Provide access to input method settings where appropriate.
- Do not implement a custom keyboard unless explicitly requested.
- Do not assume KeyboardPlate is a standard Android IME.

## 13. User Interface

Preserve the lightweight visual approach of the original launcher.

The interface should provide:

- Application launcher.
- Input source selector.
- Television settings.
- Picture settings.
- Audio settings.
- System settings.
- Optional hardware diagnostics.

Rules:

- Design for television viewing distance.
- Support landscape orientation.
- Support 720p, 1080p, and higher resolutions.
- Use readable typography.
- Use clear focus indicators.
- Avoid excessive animations.
- Avoid unnecessary visual effects.
- Avoid touch-only controls.
- Support D-Pad navigation for sliders and selectors.
- Keep frequently used functions easily accessible.
- Do not display unsupported hardware controls.

## 14. Permissions and Privileges

Start with a regular Android application.

Preferred implementation order:

1. Public Android APIs.
2. Existing exported system Activities.
3. Verified OEM APIs.
4. Privileged system integration.
5. Minimal privileged helper, only when necessary.

Rules:

- Do not request root by default.
- Do not assume ADB root grants application root.
- Do not assume installation into `/system/priv-app` grants all permissions.
- Do not disable SELinux.
- Do not bypass Android permission checks.
- Do not modify system partitions automatically.
- Do not modify boot images.
- Do not modify factory configuration.
- Do not replace system framework libraries.
- Do not introduce arbitrary shell execution interfaces.
- Do not expose privileged operations over the network.

Any privileged integration requires explicit approval and documented security implications.

## 15. Stock Firmware Investigation

Use original firmware components as references for hardware integration.

Relevant packages:

```text
com.kivi.launcher
com.kivi.launcher_v2
com.wezom.kivilauncher
com.wezom.kiviremoteserver
com.hikeen.keyboardplate
com.hikeen.factorymenu
com.android.tv
com.realtek.tv.hdmitvinput
```

Relevant firmware locations:

```text
/system/framework/
/system/priv-app/
/system/app/
/system/usr/keylayout/
/system/vendor/lib/
/vendor/lib/
```

Preferred investigation tools:

- ADB.
- JADX.
- Apktool.
- AAPT.
- Baksmali.
- Readelf.
- Ripgrep.

Rules:

- Perform read-only investigation by default.
- Keep extracted firmware artifacts outside production source directories.
- Do not commit proprietary APKs, libraries, or complete decompiled firmware.
- Do not redistribute proprietary firmware components.
- Document discovered interfaces and behavior.
- Keep unverified findings clearly marked.
- Do not copy proprietary implementations into the project.
- Respect