package io.github.mangi.eta.ui.screens.settings

import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.mangi.eta.EtaApp
import io.github.mangi.eta.R
import io.github.mangi.eta.agent.device.BoundedRootCommandExecutor
import io.github.mangi.eta.agent.device.RootAccess
import io.github.mangi.eta.agent.inspect.AppInspectCalibrator
import io.github.mangi.eta.agent.inspect.AppInspectConfig
import io.github.mangi.eta.agent.inspect.AppInspectConfigStore
import io.github.mangi.eta.agent.inspect.AppInspectTier
import io.github.mangi.eta.config.Prefs
import io.github.mangi.eta.core.AndroidAgentLogger
import io.github.mangi.eta.ui.components.DialogActions
import io.github.mangi.eta.ui.components.FooterHint
import io.github.mangi.eta.ui.components.ScaffoldPage
import io.github.mangi.eta.ui.components.SettingsTextField
import io.github.mangi.eta.ui.components.currentGlassOverlayBackdrop
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.glass.GlassDialog
import top.yukonga.miuix.kmp.preference.CheckboxPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference

/**
 * 应用运行时透视设置：功能与运行环境 / 透视尺度 / 隐私与安全护栏 /
 * 本机 ART 自校准四分组。默认关闭；无 Root 时启用开关只弹 toast 不落盘；
 * 高级档须弹窗确认风险后才写入 tier+riskAccepted。
 */
@Composable
internal fun AppInspectSettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var config by remember { mutableStateOf(AppInspectConfigStore.load()) }
    var blockedText by remember {
        mutableStateOf(config.customBlockedPackages.joinToString("\n"))
    }
    var allowedText by remember {
        mutableStateOf(config.customAllowedPackages.joinToString("\n"))
    }
    var showRiskDialog by remember { mutableStateOf(false) }
    var calibrating by remember { mutableStateOf(false) }
    var calibrationMessage by remember { mutableStateOf<String?>(null) }
    val rootState by RootAccess.state.collectAsStateWithLifecycle()
    val rootGranted = rootState.isGranted
    val engineReady = remember { AppInspectCalibrator.engineFile(context).isFile }
    val calibrator = remember {
        AppInspectCalibrator(
            context,
            BoundedRootCommandExecutor(AndroidAgentLogger),
        )
    }
    var cachedSummary by remember { mutableStateOf(calibrator.cachedSummary()) }
    val advanced = config.effectiveTier == AppInspectTier.ADVANCED
    val rootRequiredToast = stringResource(R.string.app_inspect_root_required_toast)
    val packagesSavedToast = stringResource(R.string.app_inspect_packages_saved)

    LaunchedEffect(Unit) {
        Prefs.initLocal(context)
        config = AppInspectConfigStore.load()
        RootAccess.refresh(context)
    }

    fun persist(next: AppInspectConfig) {
        config = next
        Prefs.initLocal(context)
        AppInspectConfigStore.save(next, Prefs.localAgentPreferences())
        // 同步到 RemotePreferences，让 Hook 入口进程组装请求时拿到一致开关。
        Prefs.reconcileAgentPreferences(EtaApp.serviceInstance)
    }

    ScaffoldPage(
        title = stringResource(R.string.app_inspect_settings_title),
        onBack = onBack,
        modifier = Modifier.imePadding(),
        overlay = {
            GlassDialog(
                show = showRiskDialog,
                backdrop = currentGlassOverlayBackdrop(),
                title = stringResource(R.string.app_inspect_risk_dialog_title),
                summary = stringResource(R.string.app_inspect_risk_dialog_summary),
                onDismissRequest = { showRiskDialog = false },
                onDismissFinished = { showRiskDialog = false },
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(R.string.app_inspect_risk_dialog_bullets),
                        modifier = Modifier.padding(bottom = 16.dp),
                    )
                    DialogActions(
                        confirmText = stringResource(R.string.app_inspect_risk_dialog_confirm),
                        onCancel = { showRiskDialog = false },
                        onConfirm = {
                            showRiskDialog = false
                            persist(
                                config.copy(
                                    tier = AppInspectTier.ADVANCED,
                                    advancedRiskAccepted = true,
                                ),
                            )
                        },
                    )
                }
            }
        },
    ) {
        item(key = "app_inspect_general") {
            Column {
                SmallTitle(stringResource(R.string.app_inspect_group_general))
                Card(
                    modifier = Modifier
                        .padding(horizontal = 12.dp)
                        .padding(bottom = 12.dp),
                ) {
                    SwitchPreference(
                        title = stringResource(R.string.app_inspect_enable_title),
                        summary = stringResource(R.string.app_inspect_enable_summary),
                        checked = config.enabled,
                        onCheckedChange = { enabled ->
                            if (enabled && !rootGranted) {
                                Toast.makeText(
                                    context,
                                    rootRequiredToast,
                                    Toast.LENGTH_SHORT,
                                ).show()
                            } else {
                                persist(config.copy(enabled = enabled))
                            }
                        },
                    )
                    BasicComponent(
                        title = stringResource(R.string.app_inspect_group_general),
                        summary = if (rootGranted) {
                            stringResource(
                                R.string.app_inspect_root_ready_notice,
                                stringResource(
                                    if (engineReady) {
                                        R.string.app_inspect_engine_ready
                                    } else {
                                        R.string.app_inspect_engine_missing
                                    },
                                ),
                            )
                        } else {
                            stringResource(R.string.app_inspect_root_missing_notice)
                        },
                    )
                }
            }
        }
        item(key = "app_inspect_tier") {
            Column {
                SmallTitle(stringResource(R.string.app_inspect_group_tier))
                Card(
                    modifier = Modifier
                        .padding(horizontal = 12.dp)
                        .padding(bottom = 12.dp),
                ) {
                    CheckboxPreference(
                        title = stringResource(R.string.app_inspect_tier_standard_title),
                        summary = stringResource(R.string.app_inspect_tier_standard_summary),
                        checked = !advanced,
                        onCheckedChange = {
                            persist(config.copy(tier = AppInspectTier.STANDARD))
                        },
                    )
                    CheckboxPreference(
                        title = stringResource(R.string.app_inspect_tier_advanced_title),
                        summary = stringResource(R.string.app_inspect_tier_advanced_summary),
                        checked = advanced,
                        onCheckedChange = {
                            if (!advanced) showRiskDialog = true
                        },
                    )
                }
            }
        }
        item(key = "app_inspect_privacy") {
            Column {
                SmallTitle(stringResource(R.string.app_inspect_group_privacy))
                Card(
                    modifier = Modifier
                        .padding(horizontal = 12.dp)
                        .padding(bottom = 12.dp),
                ) {
                    SwitchPreference(
                        title = stringResource(R.string.app_inspect_redact_sensitive_title),
                        summary = stringResource(
                            if (advanced) {
                                R.string.app_inspect_redact_sensitive_summary_adv
                            } else {
                                R.string.app_inspect_redact_sensitive_summary_std
                            },
                        ),
                        checked = if (advanced) config.redactSensitiveFields else true,
                        enabled = advanced,
                        onCheckedChange = { enabled ->
                            persist(config.copy(redactSensitiveFields = enabled))
                        },
                    )
                    SwitchPreference(
                        title = stringResource(R.string.app_inspect_allow_secure_title),
                        summary = stringResource(
                            if (advanced) {
                                R.string.app_inspect_allow_secure_summary_adv
                            } else {
                                R.string.app_inspect_allow_secure_summary_std
                            },
                        ),
                        checked = if (advanced) config.allowSecureWindow else false,
                        enabled = advanced,
                        onCheckedChange = { enabled ->
                            persist(config.copy(allowSecureWindow = enabled))
                        },
                    )
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                        SettingsTextField(
                            label = stringResource(R.string.app_inspect_blocked_packages_label),
                            value = blockedText,
                            singleLine = false,
                            onChange = { blockedText = it },
                        )
                        SettingsTextField(
                            label = stringResource(R.string.app_inspect_allowed_packages_label),
                            value = allowedText,
                            singleLine = false,
                            onChange = { allowedText = it },
                        )
                        TextButton(
                            text = stringResource(R.string.app_inspect_save_packages),
                            colors = ButtonDefaults.textButtonColorsPrimary(),
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                persist(
                                    config.copy(
                                        customBlockedPackages = AppInspectConfigStore
                                            .normalizePackages(blockedText.lines()).toSet(),
                                        customAllowedPackages = AppInspectConfigStore
                                            .normalizePackages(allowedText.lines()).toSet(),
                                    ),
                                )
                                Toast.makeText(
                                    context,
                                    packagesSavedToast,
                                    Toast.LENGTH_SHORT,
                                ).show()
                            },
                        )
                    }
                }
                FooterHint(text = stringResource(R.string.app_inspect_privacy_footer))
            }
        }
        item(key = "app_inspect_calibration") {
            Column {
                SmallTitle(stringResource(R.string.app_inspect_group_calibration))
                Card(
                    modifier = Modifier
                        .padding(horizontal = 12.dp)
                        .padding(bottom = 12.dp),
                ) {
                    BasicComponent(
                        title = stringResource(R.string.app_inspect_group_calibration),
                        summary = calibrationMessage
                            ?: cachedSummary?.let {
                                stringResource(R.string.app_inspect_calibration_cached, it)
                            }
                            ?: stringResource(R.string.app_inspect_calibration_not_run),
                    )
                    TextButton(
                        text = if (calibrating) {
                            stringResource(R.string.app_inspect_calibrating)
                        } else {
                            stringResource(R.string.app_inspect_run_calibration)
                        },
                        enabled = !calibrating && rootGranted,
                        colors = ButtonDefaults.textButtonColorsPrimary(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        onClick = {
                            calibrating = true
                            scope.launch {
                                val outcome = withContext(Dispatchers.IO) {
                                    calibrator.forceCalibrate(
                                        AppInspectCalibrator.engineFile(context),
                                    )
                                }
                                calibrating = false
                                cachedSummary = calibrator.cachedSummary()
                                calibrationMessage = if (outcome.ok) {
                                    context.getString(
                                        R.string.app_inspect_calibration_success,
                                        cachedSummary.orEmpty(),
                                    )
                                } else {
                                    "${outcome.errorCode}: ${outcome.message}"
                                }
                            }
                        },
                    )
                }
            }
        }
    }
}
