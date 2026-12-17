package io.github.mangi.eta.agent.inspect

import android.content.Context
import org.lsposed.hiddenapibypass.HiddenApiBypass

/**
 * ART 自校准探针。native 引擎（libeta_inspect.so，源自 Eta Flat 4.5.0-coexist，
 * 以 Root 身份 exec、stdin/stdout JSON 协议通信，无 JNI）以 Root 读取 Eta 自身
 * 进程内存，按类名/字段名扫描本对象并校验哨兵值，反推本机 ART 内部偏移。
 *
 * 类名、包名、字段名、字段声明序与 magic 值必须与原版一致，R8 keep 规则见
 * proguard-rules.pro；改动任何一项都会使校准扫描失败。
 */
class AppInspectCalibrationProbe(context: Context) {

    val magicA: Long = 0x4554415F494E5350L // "ETA_INSP"
    val magicB: Long = 0x3134313531363137L // "14151617"
    val sentinelInt: Int = 0x13572468
    val sentinelStr: String = "ETA_INSPECT_CALIB_ASCII_OK"
    val sentinelUtf16: String = "透视校准中文OK"
    val sentinelArr: Array<String> = arrayOf("ETA_ARR_0", "ETA_ARR_1")
    val probeClassName: String = AppInspectCalibrationProbe::class.java.name
    val windowManager: Any? = context.getSystemService("window")
    val windowManagerGlobal: Any? = resolveWindowManagerGlobal(context)

    companion object {
        const val STATIC_MAGIC: Long = 0x5354415449433031L // "STATIC01"

        internal const val PROFILE_VERSION = 2
        internal const val PROFILE_FILE_NAME = "app_inspect_profile.json"

        private fun resolveWindowManagerGlobal(context: Context): Any? {
            runCatching { HiddenApiBypass.addHiddenApiExemptions("Landroid/view/") }
            val fromGlobal = runCatching {
                val method = Class.forName("android.view.WindowManagerGlobal")
                    .getDeclaredMethod("getInstance")
                method.isAccessible = true
                method.invoke(null)
            }.getOrNull()
            if (fromGlobal != null) return fromGlobal
            return runCatching {
                val service = context.getSystemService("window") ?: return@runCatching null
                val field = service.javaClass.getDeclaredField("mGlobal")
                field.isAccessible = true
                field.get(service)
            }.getOrNull()
        }
    }
}
