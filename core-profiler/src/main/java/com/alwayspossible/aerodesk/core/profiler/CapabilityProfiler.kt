// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.core.profiler

import android.app.ActivityManager
import android.content.Context
import android.content.pm.PackageManager
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES20
import android.os.Build
import android.os.StatFs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Probes device hardware, GPU renderer, virtualization capability, storage/RAM budgets,
 * and privilege surface using pure public Android SDK APIs.
 */
class CapabilityProfiler(private val context: Context) {

    suspend fun profile(
        rootGrantVerified: Boolean,
        shizukuAvailable: Boolean,
        forceUnrootedTestMode: Boolean = false
    ): DeviceProfile = withContext(Dispatchers.Default) {
        val (totalRamMb, availableRamMb) = readMemoryMb()
        val (freeStorageMb, totalStorageMb) = readInternalStorageMb()
        val (gpuRenderer, gpuVendor) = probeEglGpuInfo()
        val gpuFamily = classifyGpuFamily(gpuRenderer, gpuVendor)

        val hasDevKvm = runCatching { File("/dev/kvm").exists() }.getOrDefault(false)
        val hasAvfFeature = runCatching {
            context.packageManager.hasSystemFeature(FEATURE_VIRTUALIZATION_FRAMEWORK)
        }.getOrDefault(false)

        val rootProbe = detectRootBinary()
        val shizukuInstalled = isPackageInstalled(SHIZUKU_PACKAGE)

        val effectiveRootVerified = rootGrantVerified && !forceUnrootedTestMode
        val effectiveShizukuAvailable = shizukuAvailable

        val privilegeMode = resolvePrivilegeMode(
            rootVerified = effectiveRootVerified,
            shizukuAvailable = effectiveShizukuAvailable
        )

        val sdkInt = Build.VERSION.SDK_INT
        val recommendedBackend = resolveRecommendedBackend(
            hasDevKvm = hasDevKvm,
            hasAvfSystemFeature = hasAvfFeature,
            androidSdkInt = sdkInt,
            totalRamMb = totalRamMb,
            privilegeMode = privilegeMode
        )

        val (ramCapPercent, ramCapMb) = computeRamCap(totalRamMb)
        val driverPackId = resolveDriverPackId(gpuFamily)
        val needsPhantomProcessNotice = sdkInt >= 31 && privilegeMode != PrivilegeMode.ROOT_SU

        DeviceProfile(
            deviceModel = Build.MODEL ?: "Unknown",
            manufacturer = Build.MANUFACTURER ?: "Unknown",
            androidSdkInt = sdkInt,
            androidRelease = Build.VERSION.RELEASE ?: sdkInt.toString(),
            supportedAbis = Build.SUPPORTED_ABIS?.toList().orEmpty(),
            totalRamMb = totalRamMb,
            availableRamMb = availableRamMb,
            freeInternalStorageMb = freeStorageMb,
            totalInternalStorageMb = totalStorageMb,
            gpuRenderer = gpuRenderer,
            gpuVendor = gpuVendor,
            gpuFamily = gpuFamily,
            hasDevKvm = hasDevKvm,
            hasAvfSystemFeature = hasAvfFeature,
            suBinaryPresent = rootProbe.present,
            suBinaryPath = rootProbe.path,
            rootMechanismHint = rootProbe.hint,
            rootGrantVerified = effectiveRootVerified,
            shizukuInstalled = shizukuInstalled,
            shizukuAvailable = effectiveShizukuAvailable,
            forcedUnrootedTestMode = forceUnrootedTestMode,
            privilegeMode = privilegeMode,
            recommendedBackend = recommendedBackend,
            ramCapMb = ramCapMb,
            ramCapPercent = ramCapPercent,
            driverPackId = driverPackId,
            needsPhantomProcessNotice = needsPhantomProcessNotice,
            profiledAtEpochMs = System.currentTimeMillis()
        )
    }

    private fun readMemoryMb(): Pair<Long, Long> {
        return runCatching {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            if (am != null) {
                val info = ActivityManager.MemoryInfo()
                am.getMemoryInfo(info)
                Pair(info.totalMem / BYTES_PER_MB, info.availMem / BYTES_PER_MB)
            } else {
                Pair(0L, 0L)
            }
        }.getOrDefault(Pair(0L, 0L))
    }

    private fun readInternalStorageMb(): Pair<Long, Long> {
        return runCatching {
            val stat = StatFs(context.filesDir.absolutePath)
            val freeMb = stat.availableBytes / BYTES_PER_MB
            val totalMb = stat.totalBytes / BYTES_PER_MB
            Pair(freeMb, totalMb)
        }.getOrDefault(Pair(0L, 0L))
    }

    private fun probeEglGpuInfo(): Pair<String, String> {
        var display: EGLDisplay = EGL14.EGL_NO_DISPLAY
        var surface: EGLSurface = EGL14.EGL_NO_SURFACE
        var eglContext: EGLContext = EGL14.EGL_NO_CONTEXT

        return try {
            display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            if (display == EGL14.EGL_NO_DISPLAY) {
                return Pair("Unavailable (No EGL display)", "Unknown")
            }

            val version = IntArray(2)
            if (!EGL14.eglInitialize(display, version, 0, version, 1)) {
                return Pair("Unavailable (EGL init failed)", "Unknown")
            }

            val configAttribs = intArrayOf(
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
                EGL14.EGL_RED_SIZE, 8,
                EGL14.EGL_GREEN_SIZE, 8,
                EGL14.EGL_BLUE_SIZE, 8,
                EGL14.EGL_NONE
            )

            val configs = arrayOfNulls<EGLConfig>(1)
            val numConfigs = IntArray(1)
            if (!EGL14.eglChooseConfig(display, configAttribs, 0, configs, 0, 1, numConfigs, 0) ||
                numConfigs[0] <= 0 || configs[0] == null
            ) {
                return Pair("Unavailable (No EGL config)", "Unknown")
            }

            val pbufferAttribs = intArrayOf(
                EGL14.EGL_WIDTH, 1,
                EGL14.EGL_HEIGHT, 1,
                EGL14.EGL_NONE
            )
            surface = EGL14.eglCreatePbufferSurface(display, configs[0], pbufferAttribs, 0)
            if (surface == EGL14.EGL_NO_SURFACE) {
                return Pair("Unavailable (No pbuffer surface)", "Unknown")
            }

            val contextAttribs = intArrayOf(
                EGL14.EGL_CONTEXT_CLIENT_VERSION, 2,
                EGL14.EGL_NONE
            )
            eglContext = EGL14.eglCreateContext(display, configs[0], EGL14.EGL_NO_CONTEXT, contextAttribs, 0)
            if (eglContext == EGL14.EGL_NO_CONTEXT) {
                return Pair("Unavailable (No GLES2 context)", "Unknown")
            }

            if (!EGL14.eglMakeCurrent(display, surface, surface, eglContext)) {
                return Pair("Unavailable (eglMakeCurrent failed)", "Unknown")
            }

            val renderer = GLES20.glGetString(GLES20.GL_RENDERER)?.trim().orEmpty()
                .ifEmpty { "Unknown Renderer" }
            val vendor = GLES20.glGetString(GLES20.GL_VENDOR)?.trim().orEmpty()
                .ifEmpty { "Unknown Vendor" }

            Pair(renderer, vendor)
        } catch (_: Throwable) {
            Pair("Unavailable (EGL exception)", "Unknown")
        } finally {
            if (display != EGL14.EGL_NO_DISPLAY) {
                runCatching {
                    EGL14.eglMakeCurrent(
                        display,
                        EGL14.EGL_NO_SURFACE,
                        EGL14.EGL_NO_SURFACE,
                        EGL14.EGL_NO_CONTEXT
                    )
                }
                if (surface != EGL14.EGL_NO_SURFACE) {
                    runCatching { EGL14.eglDestroySurface(display, surface) }
                }
                if (eglContext != EGL14.EGL_NO_CONTEXT) {
                    runCatching { EGL14.eglDestroyContext(display, eglContext) }
                }
                runCatching { EGL14.eglTerminate(display) }
            }
        }
    }

    private data class RootBinaryProbe(
        val present: Boolean,
        val path: String?,
        val hint: String?
    )

    private fun detectRootBinary(): RootBinaryProbe {
        for ((candidatePath, hint) in ROOT_BINARY_CANDIDATES) {
            val found = runCatching { File(candidatePath).exists() }.getOrDefault(false)
            if (found) {
                return RootBinaryProbe(present = true, path = candidatePath, hint = hint)
            }
        }

        val pathEnv = runCatching { System.getenv("PATH") }.getOrNull().orEmpty()
        for (dir in pathEnv.split(File.pathSeparatorChar)) {
            if (dir.isBlank()) continue
            val suFile = File(dir, "su")
            if (runCatching { suFile.exists() }.getOrDefault(false)) {
                return RootBinaryProbe(
                    present = true,
                    path = suFile.absolutePath,
                    hint = "su in PATH"
                )
            }
        }

        return RootBinaryProbe(present = false, path = null, hint = null)
    }

    private fun isPackageInstalled(packageName: String): Boolean {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    packageName,
                    PackageManager.PackageInfoFlags.of(0L)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(packageName, 0)
            }
            true
        }.getOrDefault(false)
    }

    companion object {
        private const val BYTES_PER_MB = 1024L * 1024L
        private const val FEATURE_VIRTUALIZATION_FRAMEWORK = "android.software.virtualization_framework"
        private const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
        private const val ANDROID_16_API_LEVEL = 36

        private val ROOT_BINARY_CANDIDATES = listOf(
            "/system/bin/su" to "Standard su",
            "/system/xbin/su" to "Standard su",
            "/sbin/su" to "Magisk / su",
            "/su/bin/su" to "Systemless su",
            "/vendor/bin/su" to "Vendor su",
            "/data/local/su" to "Local su",
            "/data/local/bin/su" to "Local su",
            "/data/local/xbin/su" to "Local su",
            "/system/bin/magisk" to "Magisk",
            "/sbin/magisk" to "Magisk",
            "/data/adb/magisk" to "Magisk",
            "/data/adb/ksu" to "KernelSU",
            "/data/adb/ksud" to "KernelSU",
            "/data/adb/ap" to "APatch"
        )

        fun classifyGpuFamily(renderer: String, vendor: String): GpuFamily {
            val combined = "$renderer $vendor".lowercase()
            return when {
                "adreno" in combined || "qualcomm" in combined -> GpuFamily.ADRENO
                "mali" in combined || "immortalis" in combined -> GpuFamily.MALI_IMMORTALIS
                "xclipse" in combined -> GpuFamily.XCLIPSE
                else -> GpuFamily.OTHER
            }
        }

        fun resolvePrivilegeMode(
            rootVerified: Boolean,
            shizukuAvailable: Boolean
        ): PrivilegeMode {
            return when {
                rootVerified -> PrivilegeMode.ROOT_SU
                shizukuAvailable -> PrivilegeMode.SHIZUKU
                else -> PrivilegeMode.STANDARD
            }
        }

        fun resolveRecommendedBackend(
            hasDevKvm: Boolean,
            hasAvfSystemFeature: Boolean,
            androidSdkInt: Int,
            totalRamMb: Long,
            privilegeMode: PrivilegeMode
        ): RecommendedBackend {
            // Pure integer SDK comparison; no SDK-36-only API references.
            if (hasDevKvm && hasAvfSystemFeature && androidSdkInt >= ANDROID_16_API_LEVEL) {
                return RecommendedBackend.AVF_VM
            }
            if (totalRamMb in 1L until 6500L) {
                return RecommendedBackend.LINUX_LIGHT
            }
            return if (privilegeMode == PrivilegeMode.ROOT_SU) {
                RecommendedBackend.WINE_CHROOT
            } else {
                RecommendedBackend.WINE_PROOT
            }
        }

        fun computeRamCap(totalRamMb: Long): Pair<Int, Long> {
            val percent = when {
                totalRamMb < 6500L -> 38
                totalRamMb < 14000L -> 50
                else -> 60
            }
            return Pair(percent, (totalRamMb * percent) / 100L)
        }

        fun resolveDriverPackId(gpuFamily: GpuFamily): String {
            return when (gpuFamily) {
                GpuFamily.ADRENO -> "pack-adreno-turnip-arm64"
                GpuFamily.MALI_IMMORTALIS -> "pack-mali-vortek-bcn-arm64"
                GpuFamily.XCLIPSE, GpuFamily.OTHER -> "pack-generic-vortek-arm64"
            }
        }
    }
}
