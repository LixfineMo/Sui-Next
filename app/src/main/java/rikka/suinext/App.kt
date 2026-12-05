package rikka.suinext

import android.app.Application
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.lsposed.hiddenapibypass.HiddenApiBypass
import rikka.suinext.data.BridgeClient
import rikka.suinext.data.RootManager
import rikka.suinext.data.Store

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Store.init(this)
        HiddenApiBypass.addHiddenApiExemptions("Landroid/os/ServiceManager;")
        BridgeClient.warmUp()
        Thread { RootManager.prepare() }.start()
        CoroutineScope(Dispatchers.IO).launch {
            Store.syncServiceFromServer()
            Store.syncCallLogs()
        }
    }
}
