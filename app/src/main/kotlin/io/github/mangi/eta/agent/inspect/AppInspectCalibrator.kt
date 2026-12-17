package io.github.mangi.eta.agent.inspect

import android.content.Context
import android.os.Build
import android.os.Process
import io.github.mangi.eta.agent.device.BoundedRootCommandExecutor
import java.io.File
import java.lang.ref.Reference
import java.nio.charset.StandardCharsets
import org.json.JSONObject

internal data class AppInspectCalibrationOutcome(
    val ok: Boolean,
    val profileFile: File? = null,
    val profile: JSONObject? = null,
    val fromCache: Boolean = false,
    val errorCode: String = "",
    val message: String = "",
)

/**
 * 本机 ART 自校准：构造 [AppInspectCalibrationProbe] 保活，令 native 引擎
 * （libeta_inspect.so，源自 Eta Flat 4.5.0-coexist，arm64 PIE 可执行文件，
 * 经 su 直接 exec，请求 JSON 走 stdin）以 Root 扫描 Eta 自身进程，
 * 推导 ART 偏移 profile 并缓存到 cacheDir/app_inspect_profile.json。
 * 缓存按 profile_version + Build.FINGERPRINT + boot_id 失效
 * （wmg_class_addr 是本次开机 boot image 的绝对地址）。
 */
internal class AppInspectCalibrator(
    private val context: Context,
    private val rootExecutor: BoundedRootCommandExecutor,
) {

    /** 缓存有效直用；否则跑一次校准。 */
    fun ensureProfile(engine: File): AppInspectCalibrationOutcome {
        cachedProfile()?.let { profile ->
            return AppInspectCalibrationOutcome(
                ok = true,
                profileFile = profileFile(),
                profile = profile,
                fromCache = true,
            )
        }
        return calibrate(engine)
    }

    /** 删缓存强制重校准（设置页自检按钮）。 */
    fun forceCalibrate(engine: File): AppInspectCalibrationOutcome {
        runCatching { profileFile().delete() }
        return calibrate(engine)
    }

    fun calibrate(engine: File): AppInspectCalibrationOutcome {
        if (!engine.isFile) {
            return AppInspectCalibrationOutcome(
                ok = false,
                errorCode = "BINARY_MISSING",
                message = "未找到透视引擎二进制文件：${engine.absolutePath}",
            )
        }
        val appContext = context.applicationContext ?: context
        val probe = AppInspectCalibrationProbe(appContext)
        try {
            val request = JSONObject()
                .put("mode", "calibrate")
                .put("pid", Process.myPid())
                .toString()
            val result = rootExecutor.execute(
                command = shellQuote(engine.absolutePath),
                timeoutMillis = CALIBRATE_TIMEOUT_MS,
                maxOutputBytes = CALIBRATE_MAX_OUTPUT_BYTES,
                input = request.toByteArray(StandardCharsets.UTF_8),
            )
            val response = runCatching {
                JSONObject(result.stdout.trim())
            }.getOrNull()
            if (response != null && !response.optBoolean("ok", false)) {
                return AppInspectCalibrationOutcome(
                    ok = false,
                    errorCode = response.optString("code", "CALIBRATION_FAILED")
                        .ifBlank { "CALIBRATION_FAILED" },
                    message = response.optString("message", "自校准失败").ifBlank { "自校准失败" },
                )
            }
            if (!result.ok) {
                return AppInspectCalibrationOutcome(
                    ok = false,
                    errorCode = result.errorCode.ifBlank { "CALIBRATION_FAILED" },
                    message = result.stderr.trim()
                        .ifBlank { "自校准命令执行失败（exit=${result.exitCode}）" },
                )
            }
            if (response == null) {
                return AppInspectCalibrationOutcome(
                    ok = false,
                    errorCode = "CALIBRATION_PARSE_ERROR",
                    message = "自校准返回格式无效",
                )
            }
            val profile = response.optJSONObject("profile")
                ?: return AppInspectCalibrationOutcome(
                    ok = false,
                    errorCode = "CALIBRATION_EMPTY",
                    message = "自校准结果缺少 profile 对象",
                )
            val cacheFile = profileFile()
            val wrapped = JSONObject()
                .put("profile_version", AppInspectCalibrationProbe.PROFILE_VERSION)
                .put("fingerprint", Build.FINGERPRINT)
                .put("boot_id", bootId())
                .put("profile", profile)
            runCatching { cacheFile.writeText(wrapped.toString(), StandardCharsets.UTF_8) }
            return AppInspectCalibrationOutcome(
                ok = true,
                profileFile = cacheFile,
                profile = profile,
                fromCache = false,
            )
        } finally {
            Reference.reachabilityFence(probe)
        }
    }

    /** 校验 version/fingerprint/boot_id 且 wmg_class_addr 非空才视为有效缓存。 */
    fun cachedProfile(): JSONObject? {
        val file = profileFile()
        if (!file.isFile) return null
        return runCatching {
            val wrapped = JSONObject(file.readText(StandardCharsets.UTF_8))
            if (wrapped.optInt("profile_version", -1) != AppInspectCalibrationProbe.PROFILE_VERSION) {
                return@runCatching null
            }
            if (wrapped.optString("fingerprint") != Build.FINGERPRINT) return@runCatching null
            val currentBootId = bootId()
            if (currentBootId.isNotEmpty() && wrapped.optString("boot_id") != currentBootId) {
                return@runCatching null
            }
            val profile = wrapped.optJSONObject("profile") ?: return@runCatching null
            if (profile.optString("wmg_class_addr").isBlank()) return@runCatching null
            profile
        }.getOrNull()
    }

    /** 设置页状态行摘要，如 `wmg=0x… (sDefault+N, strCount+M)`；无缓存返回 null。 */
    fun cachedSummary(): String? {
        val profile = cachedProfile() ?: return null
        val wmg = profile.optString("wmg_class_addr", "?")
        val sDefaultOffset = profile.optInt("wmg_sdefault_offset", -1)
        val stringCountOffset = profile.optInt("string_count_off", -1)
        return "wmg=$wmg (sDefault+$sDefaultOffset, strCount+$stringCountOffset)"
    }

    fun profileFile(): File =
        File(context.cacheDir, AppInspectCalibrationProbe.PROFILE_FILE_NAME)

    private fun bootId(): String = runCatching {
        File(BOOT_ID_PATH).readText(StandardCharsets.UTF_8).trim()
    }.getOrDefault("")

    companion object {
        private const val BOOT_ID_PATH = "/proc/sys/kernel/random/boot_id"
        private const val CALIBRATE_TIMEOUT_MS = 8_000L
        private const val CALIBRATE_MAX_OUTPUT_BYTES = 64 * 1024

        /** 引擎位于 nativeLibraryDir（legacy packaging 解压），路径单引号转义后 exec。 */
        fun engineFile(context: Context): File =
            File(context.applicationInfo.nativeLibraryDir, ENGINE_FILE_NAME)

        const val ENGINE_FILE_NAME = "libeta_inspect.so"

        fun shellQuote(value: String): String =
            "'" + value.replace("'", "'\"'\"'") + "'"
    }
}
