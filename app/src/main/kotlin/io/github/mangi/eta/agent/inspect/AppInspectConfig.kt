package io.github.mangi.eta.agent.inspect

import android.content.SharedPreferences
import io.github.mangi.eta.config.Prefs
import org.json.JSONArray

/** 应用运行时透视档位；[wireValue] 为持久化与工具结果中的稳定值。 */
internal enum class AppInspectTier(val wireValue: String) {
    STANDARD("standard"),
    ADVANCED("advanced"),
    ;

    companion object {
        fun fromWireValue(raw: String?): AppInspectTier =
            entries.firstOrNull { it.wireValue.equals(raw?.trim(), ignoreCase = true) } ?: STANDARD
    }
}

/**
 * 应用运行时透视配置。默认关闭；高级档必须同时确认风险才生效，
 * 只改 [tier] 未确认时仍按默认档执行且 schema 只暴露默认档动作。
 */
internal data class AppInspectConfig(
    val enabled: Boolean = false,
    val tier: AppInspectTier = AppInspectTier.STANDARD,
    val advancedRiskAccepted: Boolean = false,
    val allowSecureWindow: Boolean = false,
    val redactSensitiveFields: Boolean = true,
    val customBlockedPackages: Set<String> = emptySet(),
    val customAllowedPackages: Set<String> = emptySet(),
) {
    val effectiveTier: AppInspectTier
        get() = if (tier == AppInspectTier.ADVANCED && advancedRiskAccepted) {
            AppInspectTier.ADVANCED
        } else {
            AppInspectTier.STANDARD
        }

    /** 默认档强制脱敏；高级档随开关。 */
    val effectiveRedactSensitiveFields: Boolean
        get() = effectiveTier == AppInspectTier.STANDARD || redactSensitiveFields

    /** 仅高级档且开关开启时才允许透视 FLAG_SECURE 窗口。 */
    val effectiveAllowSecureWindow: Boolean
        get() = effectiveTier == AppInspectTier.ADVANCED && allowSecureWindow
}

/**
 * 7 个 key 的 load/save，与仓内 [Prefs] 一致存 SharedPreferences：
 * App/Runtime 进程读本地 Agent 配置，Hook 入口进程读 RemotePreferences
 * （保存与 reconcile 时同步，见 Prefs.reconcileAgentPreferences）。
 */
internal object AppInspectConfigStore {

    fun load(preferences: SharedPreferences? = Prefs.agentPreferences()): AppInspectConfig {
        if (preferences == null) return AppInspectConfig()
        fun bool(key: String, default: Boolean): Boolean =
            runCatching { preferences.getBoolean(key, default) }.getOrDefault(default)
        fun string(key: String, default: String): String =
            runCatching { preferences.getString(key, default) }.getOrNull() ?: default
        return AppInspectConfig(
            enabled = bool(Prefs.Keys.AGENT_APP_INSPECT_ENABLED, false),
            tier = AppInspectTier.fromWireValue(
                string(Prefs.Keys.AGENT_APP_INSPECT_TIER, AppInspectTier.STANDARD.wireValue),
            ),
            advancedRiskAccepted = bool(Prefs.Keys.AGENT_APP_INSPECT_ADVANCED_RISK_ACCEPTED, false),
            allowSecureWindow = bool(Prefs.Keys.AGENT_APP_INSPECT_ALLOW_SECURE_WINDOW, false),
            redactSensitiveFields = bool(Prefs.Keys.AGENT_APP_INSPECT_REDACT_SENSITIVE_FIELDS, true),
            customBlockedPackages = decodePackages(
                string(Prefs.Keys.AGENT_APP_INSPECT_BLOCKED_PACKAGES_JSON, "[]"),
            ),
            customAllowedPackages = decodePackages(
                string(Prefs.Keys.AGENT_APP_INSPECT_ALLOWED_PACKAGES_JSON, "[]"),
            ),
        )
    }

    /** 整表一次 commit 写 7 个 key；包名集合序列化前 trim/去空/去重/排序。 */
    fun save(config: AppInspectConfig, preferences: SharedPreferences?): Boolean {
        val target = preferences ?: return false
        return runCatching {
            target.edit()
                .putBoolean(Prefs.Keys.AGENT_APP_INSPECT_ENABLED, config.enabled)
                .putString(Prefs.Keys.AGENT_APP_INSPECT_TIER, config.tier.wireValue)
                .putBoolean(
                    Prefs.Keys.AGENT_APP_INSPECT_ADVANCED_RISK_ACCEPTED,
                    config.advancedRiskAccepted,
                )
                .putBoolean(Prefs.Keys.AGENT_APP_INSPECT_ALLOW_SECURE_WINDOW, config.allowSecureWindow)
                .putBoolean(
                    Prefs.Keys.AGENT_APP_INSPECT_REDACT_SENSITIVE_FIELDS,
                    config.redactSensitiveFields,
                )
                .putString(
                    Prefs.Keys.AGENT_APP_INSPECT_BLOCKED_PACKAGES_JSON,
                    encodePackages(config.customBlockedPackages),
                )
                .putString(
                    Prefs.Keys.AGENT_APP_INSPECT_ALLOWED_PACKAGES_JSON,
                    encodePackages(config.customAllowedPackages),
                )
                .commit()
        }.getOrDefault(false)
    }

    fun encodePackages(packages: Collection<String>): String =
        JSONArray(normalizePackages(packages)).toString()

    fun decodePackages(raw: String?): Set<String> {
        if (raw.isNullOrBlank()) return emptySet()
        return runCatching {
            val array = JSONArray(raw)
            normalizePackages(List(array.length()) { array.optString(it) }).toSet()
        }.getOrDefault(emptySet())
    }

    fun normalizePackages(packages: Collection<String>): List<String> =
        packages.map { it.trim() }.filter { it.isNotEmpty() }.distinct().sorted()
}
