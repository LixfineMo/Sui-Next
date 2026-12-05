package rikka.suinext.ui.util

import android.content.Context
import android.widget.Toast
import androidx.annotation.StringRes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import rikka.suinext.R
import rikka.suinext.data.BridgeClient
import rikka.suinext.data.CallKind
import rikka.suinext.data.Store

object Actions {

    private val scope = CoroutineScope(Dispatchers.IO)

    fun toast(context: Context, text: String) {
        Toast.makeText(context.applicationContext, text, Toast.LENGTH_SHORT).show()
    }

    /** 在 IO 线程执行服务端动作，写调用记录，并给出结果反馈。 */
    fun run(
        context: Context,
        @StringRes labelRes: Int,
        logDetail: String,
        block: () -> Boolean,
    ) {
        val appContext = context.applicationContext
        val label = appContext.getString(labelRes)
        scope.launch {
            val ok = try {
                block()
            } catch (e: Throwable) {
                false
            }
            Store.addLog(0, CallKind.API, logDetail)
            withContext(Dispatchers.Main) {
                toast(
                    appContext,
                    if (ok) appContext.getString(R.string.action_done, label)
                    else appContext.getString(R.string.action_unavailable, label),
                )
            }
        }
    }

    fun reloadShellConfig(context: Context) = run(
        context,
        R.string.reload_shell,
        "reloadShellConfig",
    ) { BridgeClient.reloadShellConfig() }

    fun checkUpdate(context: Context) {
        val appContext = context.applicationContext
        scope.launch {
            val version = BridgeClient.getServiceVersion()
            val uiApk = BridgeClient.hasEmbeddedUiApk()
            Store.addLog(0, CallKind.API, "getVersion")
            withContext(Dispatchers.Main) {
                toast(
                    appContext,
                    if (version == null) {
                        appContext.getString(R.string.update_no_service)
                    } else {
                        appContext.getString(
                            R.string.update_current,
                            version,
                            appContext.getString(if (uiApk) R.string.value_yes else R.string.value_no),
                        )
                    },
                )
            }
        }
    }
}
