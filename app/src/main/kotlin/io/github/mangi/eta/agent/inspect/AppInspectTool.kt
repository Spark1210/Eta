package io.github.mangi.eta.agent.inspect

import android.content.Context
import io.github.mangi.eta.agent.device.BoundedRootCommandExecutor
import java.io.File
import java.nio.charset.StandardCharsets
import org.json.JSONArray
import org.json.JSONObject

/**
 * app_inspect 执行器：门控（解析前台包名前后各一次）→ 前台包名解析 →
 * pidof → ART 自校准 → su exec native 引擎（libeta_inspect.so，源自
 * Eta Flat 4.5.0-coexist；stdin 请求 JSON / stdout 响应 JSON，只读零注入）
 * → 补字段 + Kotlin 层脱敏。引擎缺失/校准失败/native 失败时
 * view_tree 回落 dumpsys activity top 视图树摘要。
 */
internal class AppInspectTool(
    private val context: Context,
    private val rootExecutor: BoundedRootCommandExecutor,
    private val configProvider: () -> AppInspectConfig = { AppInspectConfigStore.load() },
    private val rootAvailable: () -> Boolean,
    private val activeDisplayId: () -> Int,
    private val engineProvider: () -> File = { AppInspectCalibrator.engineFile(context) },
    private val calibrator: AppInspectCalibrator = AppInspectCalibrator(context, rootExecutor),
) {

    fun execute(args: JSONObject): String {
        val action = args.optString("action").trim()
        if (action !in AppInspectPolicy.ALL_ACTIONS) {
            return errorResult(
                "INVALID_ARGUMENT",
                "不支持的透视动作：${action.ifEmpty { "<empty>" }}",
            )
        }
        val config = configProvider()
        var packageName = args.optString("package_name").trim()
        val displayId = when {
            args.has("display_id") -> args.optInt("display_id", -1)
            packageName.isEmpty() -> activeDisplayId()
            else -> -1
        }
        if (packageName.isNotEmpty() && !PACKAGE_NAME_REGEX.matches(packageName)) {
            return errorResult("INVALID_ARGUMENT", "package_name 格式无效：$packageName")
        }
        when (val gate = AppInspectPolicy.check(
            config, rootAvailable(), action, packageName.ifEmpty { null },
        )) {
            is AppInspectPolicy.GateResult.Denied -> return errorResult(gate.code, gate.message)
            AppInspectPolicy.GateResult.Allowed -> Unit
        }
        if (packageName.isEmpty()) {
            packageName = resolveForegroundPackage(displayId)
                ?: return errorResult(
                    "FOREGROUND_APP_UNKNOWN",
                    "未能识别显示屏 #$displayId 的前台应用包名，请显式传 package_name",
                )
        }
        when (val gate = AppInspectPolicy.check(config, rootAvailable(), action, packageName)) {
            is AppInspectPolicy.GateResult.Denied -> return errorResult(gate.code, gate.message)
            AppInspectPolicy.GateResult.Allowed -> Unit
        }

        val engine = engineProvider()
        if (!engine.isFile) {
            return if (action == "view_tree") {
                dumpsysFallback(packageName, "原生透视引擎不可用，已回落 dumpsys 视图树", args)
            } else {
                errorResult("BINARY_MISSING", "未找到原生透视引擎 libeta_inspect.so")
            }
        }

        val pid = resolvePid(packageName)
            ?: return errorResult(
                "PROCESS_NOT_RUNNING",
                "目标应用 $packageName 当前未运行或未取得 PID",
            )

        val calibration = calibrator.ensureProfile(engine)
        if (!calibration.ok || (calibration.profileFile == null && calibration.profile == null)) {
            if (action == "view_tree") {
                return dumpsysFallback(
                    packageName,
                    "ART 自校准未就绪（${calibration.errorCode}），已回落 dumpsys 视图树",
                    args,
                )
            }
            return errorResult(
                calibration.errorCode.ifBlank { "CALIBRATION_FAILED" },
                calibration.message.ifBlank { "ART 运行时自校准失败" },
            )
        }

        val request = JSONObject()
            .put("mode", action)
            .put("pid", pid)
            .put("display_id", displayId)
            .put("allow_secure", config.effectiveAllowSecureWindow)
            .put("redact_sensitive", config.effectiveRedactSensitiveFields)
        if (calibration.profile != null) {
            request.put("profile", calibration.profile)
        } else if (calibration.profileFile != null) {
            request.put("profile_path", calibration.profileFile.absolutePath)
        }
        args.optString("target_ref").trim().takeIf { it.isNotEmpty() }
            ?.let { request.put("target_ref", it) }
        args.optString("class_query").trim().takeIf { it.isNotEmpty() }
            ?.let { request.put("class_query", it) }
        args.optString("query").trim().takeIf { it.isNotEmpty() }
            ?.let { request.put("query", it) }
        if (args.has("include_gone")) {
            request.put("include_gone", args.optBoolean("include_gone", false))
        }
        if (args.has("offset")) request.put("offset", args.optInt("offset", 0))
        if (args.has("limit")) request.put("limit", args.optInt("limit", 20))
        if (args.has("max_depth")) request.put("max_depth", args.optInt("max_depth", 2))
        if (args.has("max_nodes")) request.put("max_nodes", args.optInt("max_nodes", 120))

        val result = rootExecutor.execute(
            command = AppInspectCalibrator.shellQuote(engine.absolutePath),
            timeoutMillis = INSPECT_TIMEOUT_MS,
            maxOutputBytes = INSPECT_MAX_OUTPUT_BYTES,
            input = request.toString().toByteArray(StandardCharsets.UTF_8),
        )
        val response = runCatching { JSONObject(result.stdout.trim()) }.getOrNull()
        if (response != null && !response.optBoolean("ok", false)) {
            val code = response.optString("code", "INSPECT_FAILED").ifBlank { "INSPECT_FAILED" }
            if (action == "view_tree" && code in FALLBACK_NATIVE_CODES) {
                return dumpsysFallback(
                    packageName,
                    "进程 $packageName 为受限/32位架构（$code），已自动回落 dumpsys 视图树",
                    args,
                )
            }
            return response.toString()
        }
        if (result.ok) {
            if (response == null) {
                return errorResult("INSPECT_PARSE_ERROR", "透视引擎返回了无法解析的 JSON 输出")
            }
            response.put("package_name", packageName)
            response.put("tier", config.effectiveTier.wireValue)
            if (result.truncated) response.put("output_truncated", true)
            val redacted = JSONObject(response.toString())
            AppInspectPolicy.redact(redacted, config.effectiveRedactSensitiveFields)
            return redacted.toString()
        }
        if (action == "view_tree") {
            val reason = result.errorCode.ifBlank { "exit=${result.exitCode}" }
            return dumpsysFallback(packageName, "原生透视命令失败（$reason），已回落 dumpsys", args)
        }
        return errorResult(
            result.errorCode.ifBlank { "INSPECT_EXEC_FAILED" },
            result.stderr.trim().ifBlank { "透视命令执行失败（exit=${result.exitCode}）" },
        )
    }

    /** su dumpsys window displays → 失败/无果再 dumpsys activity activities。 */
    private fun resolveForegroundPackage(displayId: Int): String? {
        for (command in listOf("dumpsys window displays", "dumpsys activity activities")) {
            val result = rootExecutor.execute(
                command = command,
                timeoutMillis = DUMPSYS_TIMEOUT_MS,
                maxOutputBytes = DUMPSYS_MAX_OUTPUT_BYTES,
            )
            if (!result.ok) continue
            parseForegroundPackage(result.stdout, displayId)?.let { return it }
        }
        return null
    }

    private fun resolvePid(packageName: String): Int? {
        val result = rootExecutor.execute(
            command = "pidof -s ${AppInspectCalibrator.shellQuote(packageName)}",
            timeoutMillis = PIDOF_TIMEOUT_MS,
            maxOutputBytes = PIDOF_MAX_OUTPUT_BYTES,
        )
        if (!result.ok) return null
        return result.stdout.trim().split(WHITESPACE_REGEX)
            .firstNotNullOfOrNull { it.toIntOrNull() }
            ?.takeIf { it > 0 }
    }

    /** dumpsys activity top 回落：解析 View Hierarchy 段，跳过 GONE，query 过滤。 */
    private fun dumpsysFallback(packageName: String, reason: String, args: JSONObject): String {
        val result = rootExecutor.execute(
            command = "dumpsys activity top",
            timeoutMillis = FALLBACK_TIMEOUT_MS,
            maxOutputBytes = INSPECT_MAX_OUTPUT_BYTES,
        )
        if (!result.ok) {
            return errorResult(
                result.errorCode.ifBlank { "DUMPSYS_FAILED" },
                result.stderr.trim().ifBlank { "dumpsys activity top 执行失败" },
            )
        }
        val maxNodes = args.optInt("max_nodes", 120).coerceIn(1, 300)
        val query = args.optString("query").trim()
        val nodes = JSONArray()
        var truncated = false
        var inHierarchy = false
        var hierarchyPackage = ""
        for (line in result.stdout.lineSequence()) {
            if (hierarchyPackage.isEmpty()) {
                ACTIVITY_REGEX.find(line)?.groupValues?.getOrNull(1)
                    ?.takeIf { PACKAGE_NAME_REGEX.matches(it) }
                    ?.let { hierarchyPackage = it }
            }
            if (!inHierarchy) {
                if (line.trimStart().startsWith("View Hierarchy:")) inHierarchy = true
                continue
            }
            if (line.isNotBlank() && !line.startsWith(" ")) break
            val match = VIEW_NODE_REGEX.find(line) ?: continue
            val className = match.groupValues[2].substringBefore('@')
            val flags = match.groupValues[4]
            if (flags.firstOrNull() == 'G') continue
            val rest = match.groupValues[9]
            val id = VIEW_ID_REGEX.find(rest)?.groupValues?.getOrNull(1).orEmpty()
            if (query.isNotEmpty() &&
                !className.contains(query, ignoreCase = true) &&
                !id.contains(query, ignoreCase = true)
            ) {
                continue
            }
            if (nodes.length() >= maxNodes) {
                truncated = true
                break
            }
            val node = JSONObject()
                .put("class", className)
                .put(
                    "bounds",
                    JSONArray()
                        .put(match.groupValues[5].toIntOrNull() ?: 0)
                        .put(match.groupValues[6].toIntOrNull() ?: 0)
                        .put(match.groupValues[7].toIntOrNull() ?: 0)
                        .put(match.groupValues[8].toIntOrNull() ?: 0),
                )
                .put("visible", flags.firstOrNull() == 'V')
                .put("enabled", flags.getOrNull(2) == 'E')
            if (flags.getOrNull(5) == 'C') node.put("clickable", true)
            if (id.isNotEmpty()) node.put("id", id)
            nodes.put(node)
        }
        return JSONObject()
            .put("ok", true)
            .put("backend", "dumpsys_fallback")
            .put("package_name", hierarchyPackage.ifEmpty { packageName })
            .put("nodes", nodes)
            .put("node_count", nodes.length())
            .put("truncated", truncated)
            .put("note", "已回落至 dumpsys 视图树摘要（不含内存业务对象数据）")
            .put("fallback_reason", reason)
            .toString()
    }

    private fun errorResult(code: String, message: String): String =
        JSONObject().put("ok", false).put("code", code).put("message", message).toString()

    companion object {
        private const val DUMPSYS_TIMEOUT_MS = 3_000L
        private const val DUMPSYS_MAX_OUTPUT_BYTES = 128 * 1024
        private const val PIDOF_TIMEOUT_MS = 2_000L
        private const val PIDOF_MAX_OUTPUT_BYTES = 4 * 1024
        private const val INSPECT_TIMEOUT_MS = 6_500L
        private const val INSPECT_MAX_OUTPUT_BYTES = 256 * 1024
        private const val FALLBACK_TIMEOUT_MS = 4_000L

        private val FALLBACK_NATIVE_CODES = setOf(
            "UNSUPPORTED_ARCH", "PROFILE_REQUIRED", "CALIBRATION_FAILED",
        )

        private val PACKAGE_NAME_REGEX = Regex("""^[A-Za-z0-9_]+(\.[A-Za-z0-9_]+)+$""")
        private val WHITESPACE_REGEX = Regex("""\s+""")
        private val ACTIVITY_REGEX = Regex("""ACTIVITY\s+([A-Za-z0-9_$.]+)/([A-Za-z0-9_$.]+)\s+""")
        private val RESUMED_REGEX = Regex(
            """(?:mResumedActivity|topResumedActivity|ResumedActivity)[^\n]*?\s([A-Za-z0-9_.]+)/([A-Za-z0-9_.$]+)""",
        )
        private val CURRENT_FOCUS_REGEX = Regex(
            """mCurrentFocus=Window\{[^\}]*\s([A-Za-z0-9_.]+)/[^\s\}]+\}""",
        )
        private val DISPLAY_REGEX = Regex("""^\s*Display\s+#(\d+)\b""", RegexOption.MULTILINE)
        private val VIEW_NODE_REGEX = Regex(
            """^(\s*)([A-Za-z0-9_.@$]+)\{([0-9a-fA-F]+)\s+([VGIF.A-Za-z]{6,12})(?:\s+[A-Za-z.]{6,12})?\s+([-\d]+),([-\d]+)-([-\d]+),([-\d]+)(?:\s+(.*))?\}$""",
        )
        private val VIEW_ID_REGEX = Regex("""(?:^|\s)(#[\da-fA-F]+|app:id/[^\s}]+|android:id/[^\s}]+)""")

        /** 按 display_id 切段后依次取 resumed / currentFocus / 末个 ACTIVITY 包名。 */
        internal fun parseForegroundPackage(output: String, displayId: Int): String? {
            if (output.isBlank()) return null
            var section = output
            val displayMatches = DISPLAY_REGEX.findAll(output).toList()
            if (displayMatches.isNotEmpty()) {
                val index = displayMatches.indexOfFirst {
                    it.groupValues[1].toIntOrNull() == displayId
                }
                if (index >= 0) {
                    val start = displayMatches[index].range.first
                    val end = displayMatches.getOrNull(index + 1)?.range?.first ?: output.length
                    section = output.substring(start, end)
                }
            }
            RESUMED_REGEX.find(section)?.groupValues?.getOrNull(1)
                ?.takeIf { PACKAGE_NAME_REGEX.matches(it) }
                ?.let { return it }
            CURRENT_FOCUS_REGEX.find(section)?.groupValues?.getOrNull(1)
                ?.takeIf { PACKAGE_NAME_REGEX.matches(it) }
                ?.let { return it }
            return ACTIVITY_REGEX.findAll(section).lastOrNull()?.groupValues?.getOrNull(1)
                ?.takeIf { PACKAGE_NAME_REGEX.matches(it) }
        }
    }
}
