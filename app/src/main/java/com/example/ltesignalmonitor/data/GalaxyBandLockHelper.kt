package com.example.ltesignalmonitor.data

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.net.toUri

/**
 * Samsung Galaxy 向けの標準バンド選択画面・ServiceMode・ネットワーク設定を
 * 安全な Android Intent 経由で起動するためのヘルパー。
 */
object GalaxyBandLockHelper {

    const val SERVICE_MODE_CODE = "*#2263#"
    const val RADIO_INFO_CODE = "*#*#4636#*#*"

    data class LaunchResult(
        val launched: Boolean,
        val message: String
    )

    fun isSamsungDevice(): Boolean {
        return Build.MANUFACTURER.equals("samsung", ignoreCase = true) ||
            Build.BRAND.equals("samsung", ignoreCase = true)
    }

    /**
     * Samsung の SEM_PLATFORM_INT から One UI バージョンを算出する（例: 150100 → One UI 6.1）。
     */
    internal fun formatOneUi(semPlatformInt: Int): String? {
        if (semPlatformInt < 100000) return null
        val major = semPlatformInt / 10000 - 9
        val minor = (semPlatformInt % 10000) / 100
        return if (major > 0) "One UI $major.$minor" else null
    }

    internal fun oneUiMajor(semPlatformInt: Int): Int? {
        if (semPlatformInt < 100000) return null
        return (semPlatformInt / 10000 - 9).takeIf { it > 0 }
    }

    private fun readSemPlatformInt(): Int? = runCatching {
        Build.VERSION::class.java.getField("SEM_PLATFORM_INT").getInt(null)
    }.getOrNull()

    fun oneUiVersionLabel(): String? = readSemPlatformInt()?.let { formatOneUi(it) }

    internal fun isBandSelectBlocked(semPlatformInt: Int?): Boolean {
        val major = semPlatformInt?.let { oneUiMajor(it) } ?: return false
        return major >= 6
    }

    /** One UI 6.0 以降は内部バンド選択画面への外部起動が制限されている可能性が高い。 */
    fun isBandSelectLikelyBlocked(): Boolean = isBandSelectBlocked(readSemPlatformInt())

    fun deviceLabel(): String {
        val manufacturer = Build.MANUFACTURER.orEmpty()
        val model = Build.MODEL.orEmpty()
        return if (model.startsWith(manufacturer, ignoreCase = true)) {
            model
        } else {
            "$manufacturer $model".trim()
        }
    }

    /**
     * Galaxy 標準の HiddenNetworkSetting（バンド選択画面）の起動を試行する。
     * One UI のバージョンやキャリア仕様により非公開化（SecurityException）されている場合は
     * 安全に捕捉し、ServiceMode (*#2263#) での手順を案内する。
     */
    fun launchGalaxyBandSelection(context: Context): LaunchResult {
        val candidates = listOf(
            ComponentName(
                "com.samsung.android.app.telephonyui",
                "com.samsung.android.app.telephonyui.hiddennetworksetting.MainActivity"
            ) to false,
            ComponentName(
                "com.samsung.android.app.telephonyui",
                "com.samsung.android.app.telephonyui.hiddennetworksetting.HiddenNetworkSettingActivity"
            ) to false,
            // One UI 4 以前の ServiceMode 直接起動（*#2263# 相当）
            ComponentName(
                "com.sec.android.RilServiceModeApp",
                "com.sec.android.RilServiceModeApp.ServiceModeApp"
            ) to true
        )

        var blockedBySecurity = false
        for ((component, includeKeycode) in candidates) {
            val intent = Intent(Intent.ACTION_MAIN).apply {
                this.component = component
                if (includeKeycode) {
                    putExtra("keycode", "2263")
                }
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            try {
                context.startActivity(intent)
                return LaunchResult(
                    launched = true,
                    message = "Galaxy バンド選択画面を開きました。"
                )
            } catch (_: SecurityException) {
                blockedBySecurity = true
            } catch (_: ActivityNotFoundException) {
                // 次の候補を試行
            } catch (_: Exception) {
                // 次の候補を試行
            }
        }

        return if (blockedBySecurity) {
            LaunchResult(
                launched = false,
                message = "この One UI バージョンまたはキャリア設定により、バンド選択画面の直接起動が OS 側で禁止されています（非Root環境では解除不可）。電話アプリで「*#2263#」（非対応機種あり）を試すか、「通信設定」をご利用ください。"
            )
        } else {
            LaunchResult(
                launched = false,
                message = "Galaxy バンド選択画面が見つかりませんでした（Samsung 以外の端末、または非対応ファームウェア）。下の ServiceMode またはモバイルネットワーク設定をお試しください。"
            )
        }
    }

    /**
     * Galaxy ServiceMode (*#2263#) をダイヤラーに入力した状態で開く。
     */
    fun openServiceModeDialer(context: Context): LaunchResult {
        return openDialerWithCode(
            context = context,
            code = SERVICE_MODE_CODE,
            label = "ServiceMode ($SERVICE_MODE_CODE)"
        )
    }

    /**
     * Android 標準の携帯電話情報 (*#*#4636#*#*) をダイヤラーに入力した状態で開く。
     */
    fun openRadioInfoDialer(context: Context): LaunchResult {
        return openDialerWithCode(
            context = context,
            code = RADIO_INFO_CODE,
            label = "携帯電話情報 ($RADIO_INFO_CODE)"
        )
    }

    /**
     * 端末のモバイルネットワーク設定画面を開く（4G/5G 優先切替等）。
     */
    fun openMobileNetworkSettings(context: Context): LaunchResult {
        val actions = listOf(
            Settings.ACTION_NETWORK_OPERATOR_SETTINGS,
            Settings.ACTION_DATA_ROAMING_SETTINGS,
            Settings.ACTION_WIRELESS_SETTINGS
        )
        for (action in actions) {
            val intent = Intent(action).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            try {
                context.startActivity(intent)
                return LaunchResult(
                    launched = true,
                    message = "モバイルネットワーク設定を開きました。"
                )
            } catch (_: Exception) {
                // 次の設定画面へフォールバック
            }
        }
        return LaunchResult(
            launched = false,
            message = "ネットワーク設定画面を開けませんでした。"
        )
    }

    fun copyCodeToClipboard(context: Context, code: String): LaunchResult {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            ?: return LaunchResult(false, "クリップボードを利用できません。")
        clipboard.setPrimaryClip(ClipData.newPlainText("Galaxy Service Code", code))
        return LaunchResult(true, "「$code」をコピーしました。標準の電話アプリに貼り付けてください。")
    }

    private fun openDialerWithCode(
        context: Context,
        code: String,
        label: String
    ): LaunchResult {
        val intent = Intent(Intent.ACTION_DIAL, "tel:${Uri.encode(code)}".toUri()).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(intent)
            LaunchResult(
                launched = true,
                message = "$label を電話アプリで開きました。末尾の「#」を再入力するとメニューが開く場合があります。"
            )
        } catch (_: Exception) {
            LaunchResult(
                launched = false,
                message = "電話アプリを起動できませんでした。「$code」をコピーして標準の電話アプリで入力してください。"
            )
        }
    }
}
