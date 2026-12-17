package io.github.mangi.eta.agent.inspect

import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

/**
 * 应用运行时透视门控与 Kotlin 层脱敏。护栏顺序与名单照 Eta Flat 原版，
 * 不得削弱：未启用 → 无 Root → 动作非法 → 高级动作未解锁 →
 * 自定义黑名单 → 内置敏感名单（仅高级档+豁免名单可放行）。
 */
internal object AppInspectPolicy {

    val STANDARD_ACTIONS: Set<String> = setOf("view_tree", "extract_list")
    val ADVANCED_ACTIONS: Set<String> = setOf("inspect_object", "find_instances")
    val ALL_ACTIONS: Set<String> = STANDARD_ACTIONS + ADVANCED_ACTIONS

    sealed interface GateResult {
        data object Allowed : GateResult
        data class Denied(val code: String, val message: String) : GateResult
    }

    fun check(
        config: AppInspectConfig,
        rootAvailable: Boolean,
        action: String,
        packageName: String?,
    ): GateResult {
        if (!config.enabled) {
            return GateResult.Denied(
                "APP_INSPECT_DISABLED",
                "应用运行时透视未开启，请先在设置页启用该功能",
            )
        }
        if (!rootAvailable) {
            return GateResult.Denied(
                "ROOT_REQUIRED",
                "应用运行时透视需要 Root 权限（process_vm_readv / 只读内存访问）",
            )
        }
        if (action !in ALL_ACTIONS) {
            return GateResult.Denied("INVALID_ARGUMENT", "不支持的透视动作：$action")
        }
        if (action in ADVANCED_ACTIONS && config.effectiveTier != AppInspectTier.ADVANCED) {
            return GateResult.Denied(
                "ADVANCED_TIER_REQUIRED",
                "动作 $action 属于高级透视档；需在设置页确认风险并切换至高级档后方可使用",
            )
        }
        val target = packageName?.trim().orEmpty()
        if (target.isNotEmpty()) {
            val customBlocked = target in config.customBlockedPackages
            val sensitive = target in SENSITIVE_PACKAGES ||
                SENSITIVE_PACKAGE_PREFIXES.any { target.startsWith(it, ignoreCase = true) }
            val exempted = config.effectiveTier == AppInspectTier.ADVANCED &&
                target in config.customAllowedPackages
            if (customBlocked || (sensitive && !exempted)) {
                return GateResult.Denied(
                    "SENSITIVE_PACKAGE_BLOCKED",
                    "目标应用（$packageName）属于受保护的敏感或黑名单应用，已拒绝透视",
                )
            }
        }
        return GateResult.Allowed
    }

    /**
     * 递归脱敏响应 JSON（与 native 层构成双层）：
     * 密码类键名恒定 `[REDACTED_PASSWORD]`；[redactSensitive] 开启时
     * 敏感鉴权键名包含匹配为 `[REDACTED]`，URL/配图类键名豁免以保住列表链接。
     */
    fun redact(value: JSONObject, redactSensitive: Boolean) {
        val keys = value.keys().asSequence().toList()
        for (key in keys) {
            val lower = key.lowercase(Locale.ROOT)
            val child = value.opt(key)
            val present = child != null && child != JSONObject.NULL
            when {
                lower in PASSWORD_KEYS || lower.endsWith("_password") -> {
                    if (present) value.put(key, "[REDACTED_PASSWORD]")
                }
                redactSensitive && lower !in REDACT_EXEMPT_KEYS &&
                    SENSITIVE_KEY_PARTS.any { lower.contains(it) } -> {
                    if (present) value.put(key, "[REDACTED]")
                }
                child is JSONObject -> redact(child, redactSensitive)
                child is JSONArray -> redact(child, redactSensitive)
            }
        }
    }

    fun redact(value: JSONArray, redactSensitive: Boolean) {
        for (index in 0 until value.length()) {
            when (val child = value.opt(index)) {
                is JSONObject -> redact(child, redactSensitive)
                is JSONArray -> redact(child, redactSensitive)
            }
        }
    }

    private val SENSITIVE_PACKAGES: Set<String> = setOf(
        "com.eg.android.AlipayGphone",
        "com.icbc",
        "com.chinamworld.main",
        "com.android.bankabc",
        "com.chinamworld.bocmbci",
        "cmb.pb",
        "com.bankcomm.Bankcomm",
        "com.unionpay",
        "com.pingan.paces.ccms",
        "com.cib.cibmb",
        "com.spdb.mobilebank.per",
        "com.x8bit.bitwarden",
        "com.bitwarden.authenticator",
        "com.agilebits.onepassword",
        "com.onepassword.android",
        "keepass2android.keepass2android",
        "com.kunzisoft.keepass.free",
        "com.kunzisoft.keepass.libre",
        "com.google.android.apps.authenticator2",
        "com.authy.authy",
        "com.azure.authenticator",
        "com.duosecurity.duomobile",
        "com.android.keychain",
        "com.android.settings.password",
        "com.android.systemui.keyguard",
    )

    private val SENSITIVE_PACKAGE_PREFIXES: List<String> = listOf(
        "com.icbc.",
        "com.cmb.",
        "com.unionpay.",
        "com.paypal.",
        "com.binance.",
        "com.okinc.",
    )

    private val PASSWORD_KEYS: Set<String> = setOf(
        "password", "passwd", "pwd", "pin_code", "pincode", "passcode", "passphrase",
    )

    private val SENSITIVE_KEY_PARTS: List<String> = listOf(
        "password", "passwd", "pwd", "token", "access_token", "refresh_token",
        "cookie", "secret", "authorization", "auth_header", "session_id",
        "sessionid", "private_key", "credential", "access_key", "secret_key",
        "api_key", "apikey", "id_card", "bank_card", "cvv", "pin_code",
    )

    private val REDACT_EXEMPT_KEYS: Set<String> = setOf(
        "url", "image_url", "cover", "cover_url", "avatar", "pic", "pic_url",
    )
}
