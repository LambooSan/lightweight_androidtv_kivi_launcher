package com.tvlauncher.tv.core

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.tv.TvInputManager
import android.os.Build

/**
 * Read-only facts about the TV for the diagnostics screen and for choosing a
 * platform later. Never calls methods on vendor services: it only checks
 * whether they are registered.
 */
object TvPlatformProbe {

    private val PROPERTIES = listOf(
        "ro.board.platform",
        "ro.boot.hardware",
        "ro.product.board",
        "ro.product.model",
        "ro.product.devicetype",
        "ro.product.custom"
    )

    private val VENDOR_SERVICES = listOf(
        "tvmanager",
        "rtk.tvservice",
        "rtk.audioservice",
        "rtk.crmservice"
    )

    private val KNOWN_PACKAGES = listOf(
        "com.android.tv",
        "com.realtek.tv.hdmitvinput",
        "com.realtek.tv.avtvinput",
        "com.realtek.tv.vgatvinput",
        "com.realtek.tv.ypptvinput",
        "com.realtek.tv.atv",
        "com.realtek.dtv",
        "com.kivi.launcher",
        "com.kivi.launcher_v2",
        "com.wezom.kivilauncher",
        "com.wezom.kiviremoteserver",
        "com.hikeen.keyboardplate"
    )

    private val KIVI_PACKAGES = setOf(
        "com.kivi.launcher",
        "com.kivi.launcher_v2",
        "com.wezom.kivilauncher",
        "com.wezom.kiviremoteserver"
    )

    enum class PackageState { MISSING, ENABLED, DISABLED }

    data class Result(
        val properties: Map<String, String>,
        val services: Map<String, Boolean?>,
        val packages: Map<String, PackageState>,
        val hasLiveTvFeature: Boolean,
        val inputs: List<InputDetails>
    ) {
        val looksRealtek: Boolean
            get() = properties["ro.board.platform"].orEmpty().startsWith("rtd") ||
                services.any { it.key.startsWith("rtk.") && it.value == true }

        val looksKivi: Boolean
            get() = packages.any { it.key in KIVI_PACKAGES && it.value != PackageState.MISSING }
    }

    data class InputDetails(
        val id: String,
        val type: Int,
        val label: String,
        val parentId: String?,
        val passthrough: Boolean,
        val state: Int?
    )

    fun isRealtekBoard(): Boolean = systemProperty("ro.board.platform").startsWith("rtd")

    /** Makes binder calls: run it on [TvExecutor]. */
    fun hasKiviPackages(context: Context): Boolean {
        val pm = context.packageManager
        return KIVI_PACKAGES.any { packageState(pm, it) != PackageState.MISSING }
    }

    /** Makes binder calls: run it on [TvExecutor]. */
    fun probe(context: Context): Result {
        val pm = context.packageManager
        return Result(
            properties = PROPERTIES.associateWith { systemProperty(it) },
            services = VENDOR_SERVICES.associateWith { isServiceRegistered(it) },
            packages = KNOWN_PACKAGES.associateWith { packageState(pm, it) },
            hasLiveTvFeature = pm.hasSystemFeature(PackageManager.FEATURE_LIVE_TV),
            inputs = inputDetails(context)
        )
    }

    private fun inputDetails(context: Context): List<InputDetails> {
        val manager = context.getSystemService(Context.TV_INPUT_SERVICE) as? TvInputManager
            ?: return emptyList()
        return try {
            manager.tvInputList.map { info ->
                InputDetails(
                    id = info.id,
                    type = info.type,
                    label = info.loadLabel(context)?.toString().orEmpty(),
                    parentId = info.parentId,
                    passthrough = info.isPassthroughInput,
                    state = try {
                        manager.getInputState(info.id)
                    } catch (_: Exception) {
                        null
                    }
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun packageState(pm: PackageManager, packageName: String): PackageState = try {
        if (pm.getApplicationInfo(packageName, 0).enabled) PackageState.ENABLED else PackageState.DISABLED
    } catch (_: Exception) {
        PackageState.MISSING
    }

    @SuppressLint("PrivateApi")
    private fun systemProperty(name: String): String = try {
        Class.forName("android.os.SystemProperties")
            .getMethod("get", String::class.java)
            .invoke(null, name) as? String ?: ""
    } catch (_: Exception) {
        ""
    }

    /**
     * True/false when the lookup worked, null when it could not be made.
     * SELinux may hide a registered service from apps: false means "not visible".
     */
    @SuppressLint("PrivateApi", "DiscouragedPrivateApi")
    private fun isServiceRegistered(name: String): Boolean? = try {
        Class.forName("android.os.ServiceManager")
            .getMethod("checkService", String::class.java)
            .invoke(null, name) != null
    } catch (_: Exception) {
        null
    }

    fun buildInfo(): Map<String, String> = linkedMapOf(
        "Manufacturer" to Build.MANUFACTURER,
        "Model" to Build.MODEL,
        "Device" to Build.DEVICE,
        "Board" to Build.BOARD,
        "Hardware" to Build.HARDWARE,
        "Android" to "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
        "Fingerprint" to Build.FINGERPRINT
    )
}
