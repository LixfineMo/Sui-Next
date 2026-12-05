package rikka.suinext.data

import android.os.IBinder
import android.os.Parcel
import android.os.ParcelFileDescriptor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

object BridgeClient {
    private const val BRIDGE_TRANSACTION_CODE = 0x5F535549
    private const val BRIDGE_DESCRIPTOR = "android.app.IActivityManager"
    private const val BRIDGE_SERVICE_NAME = "activity"
    private const val BRIDGE_ACTION_GET_BINDER = 2

    private const val DESCRIPTOR = "moe.shizuku.server.IShizukuService"
    private const val CODE_GET_APPLICATIONS = 10001
    private const val CODE_SHOW_MANAGEMENT = 10002
    private const val CODE_OPEN_APK = 10003
    private const val CODE_BATCH_UPDATE_UNCONFIGURED = 10006
    private const val CODE_SET_GLOBAL_SETTINGS = 10007
    private const val CODE_GET_GLOBAL_SETTINGS = 10008
    private const val CODE_GET_SHORTCUT_TOKEN = 10009
    private const val CODE_RELOAD_SHELL_CONFIG = 10011
    private const val CODE_UPDATE_GLOBAL_SETTINGS = 10013
    private const val CODE_SET_APP_EXTRA = 10014
    private const val CODE_GET_APP_EXTRA = 10015
    private const val CODE_GET_CALL_LOGS = 10016
    private const val CODE_CLEAR_CALL_LOGS = 10017
    private const val CODE_CLEAR_ALL_EXTRAS = 10018
    private const val CODE_SET_NEXT_SERVICE_CONFIG = 10019
    private const val CODE_GET_NEXT_SERVICE_CONFIG = 10020
    private const val CODE_GET_ALL_PERMISSION_FLAGS = 10022
    private const val CODE_SET_PERMISSION_FLAGS = 10023
    private const val CODE_REFRESH_HANDOFF = 10024
    private const val CODE_GET_SERVER_UID = 10025
    private const val CODE_GET_ZYGOTE_STATE = 10026
    private const val PERMISSION_SNAPSHOT_MAGIC = 0x53554E58
    private const val CODE_GET_VERSION = 2
    private const val CODE_NEW_PROCESS = 7
    private const val CODE_GET_FLAGS_FOR_UID = 105
    private const val MASK_PERMISSION = (1 shl 1) or (1 shl 2) or (1 shl 3) or (1 shl 4)

    private var cached: IBinder? = null

    private val deathRecipient = IBinder.DeathRecipient { cached = null }

    fun warmUp() {
        CoroutineScope(Dispatchers.IO).launch { binder() }
    }

    fun binder(): IBinder? {
        cached?.let { if (it.isBinderAlive) return it }
        val am = systemService(BRIDGE_SERVICE_NAME) ?: return null
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        val received = try {
            data.writeInterfaceToken(BRIDGE_DESCRIPTOR)
            data.writeInt(BRIDGE_ACTION_GET_BINDER)
            am.transact(BRIDGE_TRANSACTION_CODE, data, reply, 0)
            reply.readException()
            reply.readStrongBinder()
        } catch (e: Throwable) {
            null
        } finally {
            data.recycle()
            reply.recycle()
        }
        received?.linkToDeath(deathRecipient, 0)
        cached = received
        return received
    }

    fun isActive(): Boolean = binder()?.isBinderAlive == true

    private fun systemService(name: String): IBinder? = try {
        val cls = Class.forName("android.os.ServiceManager")
        cls.getDeclaredMethod("getService", String::class.java).invoke(null, name) as? IBinder
    } catch (e: Throwable) {
        null
    }

    private fun <T> call(
        code: Int,
        flags: Int = 0,
        write: Parcel.() -> Unit = {},
        read: Parcel.() -> T,
    ): T? {
        val service = binder() ?: return null
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        return try {
            data.writeInterfaceToken(DESCRIPTOR)
            write(data)
            service.transact(code, data, reply, flags)
            if (flags and IBinder.FLAG_ONEWAY == 0) reply.readException()
            read(reply)
        } catch (e: Throwable) {
            null
        } finally {
            data.recycle()
            reply.recycle()
        }
    }

    fun getGlobalSettings(): Int = call(CODE_GET_GLOBAL_SETTINGS, read = { readInt() }) ?: 0

    fun setGlobalSettings(flags: Int): Boolean = call(
        CODE_SET_GLOBAL_SETTINGS,
        write = { writeInt(flags) },
        read = { true },
    ) ?: false

    fun updateGlobalSettings(mask: Int, value: Int): Boolean = call(
        CODE_UPDATE_GLOBAL_SETTINGS,
        write = { writeInt(mask); writeInt(value) },
        read = { true },
    ) ?: false

    fun batchUpdate(modeFlags: Int): Boolean = call(
        CODE_BATCH_UPDATE_UNCONFIGURED,
        write = { writeInt(modeFlags) },
        read = { true },
    ) ?: false

    fun showManagement(): Boolean = call(
        CODE_SHOW_MANAGEMENT,
        flags = IBinder.FLAG_ONEWAY,
        read = { true },
    ) ?: false

    fun reloadShellConfig(): Boolean = call(
        CODE_RELOAD_SHELL_CONFIG,
        write = { writeLong(0L) },
        read = { true },
    ) ?: false

    fun shortcutToken(): String? = call(CODE_GET_SHORTCUT_TOKEN, read = { readString() })

    fun openApkFd(): ParcelFileDescriptor? = call(CODE_OPEN_APK, read = {
        if (readInt() == 1) ParcelFileDescriptor.CREATOR.createFromParcel(this) else null
    })

    fun getUidMode(uid: Int): Int? = call(
        CODE_GET_FLAGS_FOR_UID,
        write = { writeInt(uid); writeInt(MASK_PERMISSION) },
        read = { readInt() },
    )

    fun getAllUidModes(): Map<Int, Int>? = call(
        CODE_GET_ALL_PERMISSION_FLAGS,
        read = {
            if (readInt() != PERMISSION_SNAPSHOT_MAGIC) {
                null
            } else {
                val arr = createIntArray() ?: intArrayOf()
                buildMap {
                    var i = 0
                    while (i + 1 < arr.size) {
                        put(arr[i], arr[i + 1])
                        i += 2
                    }
                }
            }
        },
    )

    fun setUidMode(uid: Int, flags: Int): Boolean = call(
        CODE_SET_PERMISSION_FLAGS,
        write = { writeInt(uid); writeInt(flags and MASK_PERMISSION) },
        read = { readInt() >= 0 },
    ) ?: false

    fun refreshHandoff(): Boolean = call(
        CODE_REFRESH_HANDOFF,
        read = { readInt() >= 0 },
    ) ?: false

    fun forceStop(packageName: String): Boolean = call(
        CODE_NEW_PROCESS,
        write = {
            writeStringArray(arrayOf("am", "force-stop", packageName))
            writeStringArray(null)
            writeString(null)
        },
        read = { readStrongBinder(); true },
    ) ?: false

    fun getServiceVersion(): Int? = call(CODE_GET_VERSION, read = { readInt() })

    fun getServerUid(): Int = call(CODE_GET_SERVER_UID, read = { readInt() }) ?: -1

    fun zygoteInjected(): Boolean = call(CODE_GET_ZYGOTE_STATE, read = { readInt() == 1 }) ?: false

    fun setAppExtra(uid: Int, json: String): Boolean = call(
        CODE_SET_APP_EXTRA,
        write = { writeInt(uid); writeString(json) },
        read = { true },
    ) ?: false

    fun getAppExtra(uid: Int): String? = call(
        CODE_GET_APP_EXTRA,
        write = { writeInt(uid) },
        read = { readString() },
    )

    fun getCallLogs(): String? = call(CODE_GET_CALL_LOGS, read = { readString() })

    fun clearCallLogs(uid: Int): Boolean = call(
        CODE_CLEAR_CALL_LOGS,
        write = { writeInt(uid) },
        read = { true },
    ) ?: false

    fun clearAllExtras(): Boolean = call(CODE_CLEAR_ALL_EXTRAS, read = { true }) ?: false

    fun setNextServiceConfig(json: String): Boolean = call(
        CODE_SET_NEXT_SERVICE_CONFIG,
        write = { writeString(json) },
        read = { true },
    ) ?: false

    fun getNextServiceConfig(): String? = call(
        CODE_GET_NEXT_SERVICE_CONFIG,
        read = { readString() },
    )

    /** 服务端自带的 UI APK，可用于校验模块内容是否完整。 */
    fun hasEmbeddedUiApk(): Boolean {
        val fd = openApkFd() ?: return false
        fd.close()
        return true
    }

    fun applyServiceConfig(config: ServiceConfig) {
        val mask = SERVICE_FLAG_LEGACY_COMPAT or SERVICE_FLAG_KSU_NO_ESCAPE or
                SERVICE_FLAG_ADB_ROOT_ONCE or SERVICE_FLAG_ADB_ROOT_ALWAYS
        var value = 0
        if (config.legacyCompat) value = value or SERVICE_FLAG_LEGACY_COMPAT
        if (config.ksuNoEscape) value = value or SERVICE_FLAG_KSU_NO_ESCAPE
        when (config.adbRoot) {
            1 -> value = value or SERVICE_FLAG_ADB_ROOT_ONCE
            2 -> value = value or SERVICE_FLAG_ADB_ROOT_ALWAYS
        }
        updateGlobalSettings(mask, value)
    }
}
