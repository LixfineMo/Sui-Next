package rikka.suinext.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

object Store {
    private const val PENDING_WINDOW_MS = 3000L

    private lateinit var prefs: SharedPreferences
    private lateinit var appContext: Context
    private val ioScope = CoroutineScope(Dispatchers.IO)

    /** uid -> 期望权限与发起时间。写入落盘前保护本地乐观值不被快照打回。 */
    private val pendingModes = ConcurrentHashMap<Int, Pair<PermissionMode, Long>>()

    private val _theme = MutableStateFlow(ThemeConfig())
    val theme = _theme.asStateFlow()

    private val _service = MutableStateFlow(ServiceConfig())
    val service = _service.asStateFlow()

    private val _root = MutableStateFlow(RootConfig())
    val root = _root.asStateFlow()

    private val _appConfigs = MutableStateFlow(emptyMap<Int, AppConfig>())
    val appConfigs = _appConfigs.asStateFlow()

    private val _logs = MutableStateFlow(emptyList<CallRecord>())
    val logs = _logs.asStateFlow()

    private val _mockActivation = MutableStateFlow<Boolean?>(null)
    val mockActivation = _mockActivation.asStateFlow()

    private val _activated = MutableStateFlow(false)
    val activated = _activated.asStateFlow()

    fun init(context: Context) {
        appContext = context.applicationContext
        prefs = context.getSharedPreferences("sui_next", Context.MODE_PRIVATE)
        _theme.value = ThemeConfig(
            colorMode = prefs.getInt("color_mode", 0),
            keyColor = prefs.getInt("key_color", 0),
            paletteStyle = prefs.getInt("palette_style", 0),
            dynamicColor = prefs.getBoolean("dynamic_color", false),
            blur = prefs.getBoolean("blur", true),
            floatingBar = prefs.getBoolean("floating_bar", false),
            liquidGlass = prefs.getBoolean("liquid_glass", false),
        )
        _service.value = ServiceConfig(
            defaultMode = PermissionMode.entries.getOrElse(prefs.getInt("default_mode", 2)) { PermissionMode.ASK },
            adbRoot = prefs.getInt("adb_root", 0),
            ksuNoEscape = prefs.getBoolean("ksu_no_escape", false),
            legacyCompat = prefs.getBoolean("legacy_compat", false),
            userServiceTimeout = prefs.getInt("user_service_timeout", 300),
            permissionTimeout = prefs.getInt("permission_timeout", 300),
            logLevel = prefs.getInt("log_level", 1),
            restartOnChange = prefs.getBoolean("restart_on_change", false),
            updateChannel = prefs.getInt("update_channel", 0),
        )
        _root.value = RootConfig(
            manualPath = prefs.getBoolean("manual_path", false),
            managerPackage = prefs.getString("manager_package", "") ?: "",
            installPath = prefs.getString("install_path", "/data/adb/modules/sui_next") ?: "/data/adb/modules/sui_next",
            installCommand = prefs.getString("install_command", "") ?: "",
        )
        _appConfigs.value = parseConfigs(prefs.getString("app_configs", "[]") ?: "[]")
        _logs.value = parseLogs(prefs.getString("logs", "[]") ?: "[]")
        val mock = prefs.getInt("mock_activation", -1)
        _mockActivation.value = if (mock < 0) null else mock == 1
    }

    fun setTheme(config: ThemeConfig) {
        _theme.value = config
        prefs.edit()
            .putInt("color_mode", config.colorMode)
            .putInt("key_color", config.keyColor)
            .putInt("palette_style", config.paletteStyle)
            .putBoolean("dynamic_color", config.dynamicColor)
            .putBoolean("blur", config.blur)
            .putBoolean("floating_bar", config.floatingBar)
            .putBoolean("liquid_glass", config.liquidGlass)
            .apply()
    }

    fun setService(config: ServiceConfig) {
        persistService(config)
        ioScope.launch {
            BridgeClient.applyServiceConfig(config)
            BridgeClient.setNextServiceConfig(serviceConfigJson(config))
        }
    }

    private fun persistService(config: ServiceConfig) {
        _service.value = config
        prefs.edit()
            .putInt("default_mode", config.defaultMode.ordinal)
            .putInt("adb_root", config.adbRoot)
            .putBoolean("ksu_no_escape", config.ksuNoEscape)
            .putBoolean("legacy_compat", config.legacyCompat)
            .putInt("user_service_timeout", config.userServiceTimeout)
            .putInt("permission_timeout", config.permissionTimeout)
            .putInt("log_level", config.logLevel)
            .putBoolean("restart_on_change", config.restartOnChange)
            .putInt("update_channel", config.updateChannel)
            .apply()
    }

    private fun serviceConfigJson(config: ServiceConfig): String = JSONObject()
        .put("defaultMode", config.defaultMode.flags)
        .put("adbRoot", config.adbRoot)
        .put("ksuNoEscape", config.ksuNoEscape)
        .put("legacyCompat", config.legacyCompat)
        .put("userServiceTimeout", config.userServiceTimeout)
        .put("permissionTimeout", config.permissionTimeout)
        .put("logLevel", config.logLevel)
        .put("restartOnChange", config.restartOnChange)
        .put("updateChannel", config.updateChannel)
        .toString()

    /** 启动时以服务端持久化的配置为准；不再回写服务端，避免同步回环。 */
    fun syncServiceFromServer() {
        val raw = BridgeClient.getNextServiceConfig() ?: return
        if (raw.isBlank()) return
        val o = try {
            JSONObject(raw)
        } catch (e: Throwable) {
            return
        }
        if (o.length() == 0) return
        val next = ServiceConfig(
            defaultMode = PermissionMode.of(o.optInt("defaultMode", _service.value.defaultMode.flags)),
            adbRoot = o.optInt("adbRoot", _service.value.adbRoot),
            ksuNoEscape = o.optBoolean("ksuNoEscape", _service.value.ksuNoEscape),
            legacyCompat = o.optBoolean("legacyCompat", _service.value.legacyCompat),
            userServiceTimeout = o.optInt("userServiceTimeout", _service.value.userServiceTimeout),
            permissionTimeout = o.optInt("permissionTimeout", _service.value.permissionTimeout),
            logLevel = o.optInt("logLevel", _service.value.logLevel),
            restartOnChange = o.optBoolean("restartOnChange", _service.value.restartOnChange),
            updateChannel = o.optInt("updateChannel", _service.value.updateChannel),
        )
        if (next != _service.value) persistService(next)
    }

    fun setRoot(config: RootConfig) {
        _root.value = config
        prefs.edit()
            .putBoolean("manual_path", config.manualPath)
            .putString("manager_package", config.managerPackage)
            .putString("install_path", config.installPath)
            .putString("install_command", config.installCommand)
            .apply()
    }

    fun configOf(uid: Int): AppConfig = _appConfigs.value[uid] ?: AppConfig(uid = uid)

    fun setConfig(config: AppConfig) {
        _appConfigs.value = _appConfigs.value + (config.uid to config)
        prefs.edit().putString("app_configs", writeConfigs(_appConfigs.value)).apply()
        ioScope.launch {
            BridgeClient.setAppExtra(config.uid, extraJson(config))
            BridgeClient.refreshHandoff()
        }
    }

    private fun extraJson(config: AppConfig): String = JSONObject()
        .put("allowUserService", config.allowUserService)
        .put("handoffTarget", config.handoffTarget)
        .put("logEnabled", config.logEnabled)
        .put("note", config.note)
        .toString()

    fun syncExtraFromServer(uid: Int) {
        val raw = BridgeClient.getAppExtra(uid) ?: return
        if (raw.isBlank()) return
        val o = try {
            JSONObject(raw)
        } catch (e: Throwable) {
            return
        }
        if (o.length() == 0) return
        val current = configOf(uid)
        val next = current.copy(
            allowUserService = o.optBoolean("allowUserService", current.allowUserService),
            handoffTarget = o.optString("handoffTarget", current.handoffTarget),
            logEnabled = o.optBoolean("logEnabled", current.logEnabled),
            note = o.optString("note", current.note),
        )
        if (next == current) return
        _appConfigs.value = _appConfigs.value + (uid to next)
        prefs.edit().putString("app_configs", writeConfigs(_appConfigs.value)).apply()
    }

    /** 服务端记录的真实调用合并进本地记录，按 时间/uid/接口 去重。 */
    fun syncCallLogs() {
        val raw = BridgeClient.getCallLogs() ?: return
        val existing = _logs.value.mapTo(HashSet()) { "${it.time}/${it.uid}/${it.detail}" }
        val records = raw.lineSequence().mapIndexedNotNull { index, line ->
            val parts = line.split('|', limit = 3)
            if (parts.size != 3) return@mapIndexedNotNull null
            val time = parts[0].toLongOrNull() ?: return@mapIndexedNotNull null
            val uid = parts[1].toIntOrNull() ?: return@mapIndexedNotNull null
            val detail = parts[2]
            if ("$time/$uid/$detail" in existing) return@mapIndexedNotNull null
            CallRecord(time * 1000L + uid + index, uid, time, CallKind.API, detail)
        }.toList()
        if (records.isEmpty()) return
        _logs.value = (_logs.value + records).takeLast(2000)
        prefs.edit().putString("logs", writeLogs(_logs.value)).apply()
    }

    fun setMode(uid: Int, mode: PermissionMode) {
        if (!isActive()) return
        val next = configOf(uid).copy(mode = mode)
        _appConfigs.value = _appConfigs.value + (uid to next)
        prefs.edit().putString("app_configs", writeConfigs(_appConfigs.value)).apply()
        pendingModes[uid] = mode to System.currentTimeMillis()
        ioScope.launch {
            val ok = BridgeClient.setUidMode(uid, mode.flags)
            pendingModes.remove(uid)
            if (!ok) {
                BridgeClient.getUidMode(uid)?.let { syncModeFromServer(uid, it) }
            }
        }
    }

    /** 批量「默认」：移除本地配置并把服务端 flags 归零，回到未配置状态。 */
    fun clearMode(uid: Int) {
        if (!isActive()) return
        _appConfigs.value = _appConfigs.value - uid
        prefs.edit().putString("app_configs", writeConfigs(_appConfigs.value)).apply()
        pendingModes[uid] = PermissionMode.ASK to System.currentTimeMillis()
        ioScope.launch {
            BridgeClient.setUidMode(uid, 0)
            pendingModes.remove(uid)
        }
    }

    private fun guarded(uid: Int, mode: PermissionMode): Boolean {
        val pending = pendingModes[uid] ?: return false
        if (System.currentTimeMillis() - pending.second > PENDING_WINDOW_MS) {
            pendingModes.remove(uid)
            return false
        }
        if (mode != pending.first) return true
        pendingModes.remove(uid)
        return false
    }

    fun syncModeFromServer(uid: Int, flags: Int) {
        val mode = PermissionMode.of(flags)
        if (guarded(uid, mode)) return
        val current = _appConfigs.value[uid]
        if (flags == 0 && current == null) return
        if (current?.mode == mode) return
        val next = (current ?: AppConfig(uid = uid)).copy(mode = mode)
        _appConfigs.value = _appConfigs.value + (uid to next)
        prefs.edit().putString("app_configs", writeConfigs(_appConfigs.value)).apply()
    }

    fun syncModesFromServer(flagsByUid: Map<Int, Int>) {
        if (flagsByUid.isEmpty()) return
        val map = _appConfigs.value.toMutableMap()
        var changed = false
        flagsByUid.forEach { (uid, flags) ->
            val mode = PermissionMode.of(flags)
            if (guarded(uid, mode)) return@forEach
            val current = map[uid]
            if (flags == 0 && current == null) return@forEach
            if (current?.mode != mode) {
                map[uid] = (current ?: AppConfig(uid = uid)).copy(mode = mode)
                changed = true
            }
        }
        if (changed) {
            _appConfigs.value = map
            prefs.edit().putString("app_configs", writeConfigs(map)).apply()
        }
    }

    fun batchDefault(mode: PermissionMode) {
        if (!isActive()) return
        setService(_service.value.copy(defaultMode = mode))
        ioScope.launch { BridgeClient.batchUpdate(mode.flags) }
    }

    fun setMockActivation(value: Boolean?) {
        _mockActivation.value = value
        prefs.edit().putInt("mock_activation", if (value == null) -1 else if (value) 1 else 0).apply()
    }

    fun setActivated(value: Boolean) {
        _activated.value = value
    }

    fun isActive(): Boolean = _mockActivation.value ?: _activated.value

    fun addLog(uid: Int, kind: CallKind, detail: String) {
        val config = configOf(uid)
        if (!config.logEnabled && uid != 0) return
        val record = CallRecord(System.nanoTime(), uid, System.currentTimeMillis(), kind, detail)
        _logs.value = (_logs.value + record).takeLast(2000)
        prefs.edit().putString("logs", writeLogs(_logs.value)).apply()
    }

    fun clearLogs(uid: Int? = null) {
        val affected = if (uid == null) _logs.value.map { it.uid }.distinct() else listOf(uid)
        _logs.value = if (uid == null) emptyList() else _logs.value.filterNot { it.uid == uid }
        prefs.edit().putString("logs", writeLogs(_logs.value)).apply()
        ioScope.launch { affected.forEach { BridgeClient.clearCallLogs(it) } }
    }

    fun fillSampleLogs(apps: List<AppEntry>) {
        val api = listOf("getInstalledPackages", "getSystemService", "checkPermission", "bindUserService")
        val cmd = listOf("pm list packages", "id -u", "getprop ro.build.version.sdk", "dumpsys activity")
        val now = System.currentTimeMillis()
        val sample = apps.take(6).flatMapIndexed { index, app ->
            listOf(
                CallRecord(now + index * 2L, app.uid, now - index * 600000L, CallKind.API, api[index % api.size]),
                CallRecord(now + index * 2L + 1, app.uid, now - index * 600000L - 120000L, CallKind.COMMAND, cmd[index % cmd.size]),
            )
        }
        _logs.value = (_logs.value + sample).takeLast(2000)
        prefs.edit().putString("logs", writeLogs(_logs.value)).apply()
    }

    fun resetAll() {
        prefs.edit().clear().apply()
        init(appContext)
        ioScope.launch { BridgeClient.clearAllExtras() }
    }

    fun exportConfig(): String = JSONObject()
        .put("version", 1)
        .put("theme", JSONObject()
            .put("colorMode", _theme.value.colorMode)
            .put("keyColor", _theme.value.keyColor)
            .put("paletteStyle", _theme.value.paletteStyle)
            .put("dynamicColor", _theme.value.dynamicColor)
            .put("blur", _theme.value.blur)
            .put("floatingBar", _theme.value.floatingBar)
            .put("liquidGlass", _theme.value.liquidGlass))
        .put("service", JSONObject()
            .put("defaultMode", _service.value.defaultMode.ordinal)
            .put("adbRoot", _service.value.adbRoot)
            .put("ksuNoEscape", _service.value.ksuNoEscape)
            .put("legacyCompat", _service.value.legacyCompat)
            .put("userServiceTimeout", _service.value.userServiceTimeout)
            .put("permissionTimeout", _service.value.permissionTimeout)
            .put("logLevel", _service.value.logLevel)
            .put("restartOnChange", _service.value.restartOnChange)
            .put("updateChannel", _service.value.updateChannel))
        .put("root", JSONObject()
            .put("manualPath", _root.value.manualPath)
            .put("managerPackage", _root.value.managerPackage)
            .put("installPath", _root.value.installPath)
            .put("installCommand", _root.value.installCommand))
        .put("mockActivation", _mockActivation.value)
        .put("appConfigs", JSONArray().apply {
            _appConfigs.value.values.forEach { c ->
                put(JSONObject()
                    .put("uid", c.uid)
                    .put("mode", c.mode.ordinal)
                    .put("allowUserService", c.allowUserService)
                    .put("handoffTarget", c.handoffTarget)
                    .put("logEnabled", c.logEnabled)
                    .put("note", c.note))
            }
        })
        .put("logs", JSONArray().apply {
            _logs.value.forEach { r ->
                put(JSONObject()
                    .put("id", r.id)
                    .put("uid", r.uid)
                    .put("time", r.time)
                    .put("kind", r.kind.ordinal)
                    .put("detail", r.detail))
            }
        })
        .toString()

    fun importConfig(raw: String): Boolean = try {
        val o = JSONObject(raw)
        o.optJSONObject("theme")?.let {
            setTheme(ThemeConfig(
                colorMode = it.optInt("colorMode", 0),
                keyColor = it.optInt("keyColor", 0),
                paletteStyle = it.optInt("paletteStyle", 0),
                dynamicColor = it.optBoolean("dynamicColor", false),
                blur = it.optBoolean("blur", true),
                floatingBar = it.optBoolean("floatingBar", false),
                liquidGlass = it.optBoolean("liquidGlass", false),
            ))
        }
        o.optJSONObject("service")?.let {
            setService(ServiceConfig(
                defaultMode = PermissionMode.entries.getOrElse(it.optInt("defaultMode", 2)) { PermissionMode.ASK },
                adbRoot = it.optInt("adbRoot", 0),
                ksuNoEscape = it.optBoolean("ksuNoEscape", false),
                legacyCompat = it.optBoolean("legacyCompat", false),
                userServiceTimeout = it.optInt("userServiceTimeout", 300),
                permissionTimeout = it.optInt("permissionTimeout", 300),
                logLevel = it.optInt("logLevel", 1),
                restartOnChange = it.optBoolean("restartOnChange", false),
                updateChannel = it.optInt("updateChannel", 0),
            ))
        }
        o.optJSONObject("root")?.let {
            setRoot(RootConfig(
                manualPath = it.optBoolean("manualPath", false),
                managerPackage = it.optString("managerPackage", ""),
                installPath = it.optString("installPath", "/data/adb/modules/sui_next"),
                installCommand = it.optString("installCommand", ""),
            ))
        }
        if (o.has("mockActivation") && o.isNull("mockActivation")) {
            setMockActivation(null)
        } else if (o.has("mockActivation")) {
            setMockActivation(o.optBoolean("mockActivation", false))
        }
        o.optJSONArray("appConfigs")?.let { array ->
            val map = buildMap<Int, AppConfig> {
                for (i in 0 until array.length()) {
                    val c = array.getJSONObject(i)
                    val uid = c.getInt("uid")
                    put(uid, AppConfig(
                        uid = uid,
                        mode = PermissionMode.entries.getOrElse(c.optInt("mode", 2)) { PermissionMode.ASK },
                        allowUserService = c.optBoolean("allowUserService", true),
                        handoffTarget = c.optString("handoffTarget", ""),
                        logEnabled = c.optBoolean("logEnabled", false),
                        note = c.optString("note", ""),
                    ))
                }
            }
            _appConfigs.value = map
            prefs.edit().putString("app_configs", writeConfigs(map)).apply()
        }
        o.optJSONArray("logs")?.let { array ->
            val list = buildList {
                for (i in 0 until array.length()) {
                    val r = array.getJSONObject(i)
                    add(CallRecord(
                        r.getLong("id"),
                        r.getInt("uid"),
                        r.getLong("time"),
                        if (r.optInt("kind", 0) == 1) CallKind.COMMAND else CallKind.API,
                        r.getString("detail"),
                    ))
                }
            }
            _logs.value = list
            prefs.edit().putString("logs", writeLogs(list)).apply()
        }
        ioScope.launch {
            if (!isActive()) return@launch
            _appConfigs.value.values.forEach { config ->
                BridgeClient.setUidMode(config.uid, config.mode.flags)
                BridgeClient.setAppExtra(config.uid, extraJson(config))
            }
        }
        true
    } catch (e: Throwable) {
        false
    }

    fun formatTime(time: Long): String = SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(time))

    private fun parseConfigs(raw: String): Map<Int, AppConfig> {
        val array = JSONArray(raw)
        return buildMap {
            for (i in 0 until array.length()) {
                val o = array.getJSONObject(i)
                val uid = o.getInt("uid")
                put(uid, AppConfig(
                    uid = uid,
                    mode = PermissionMode.entries.getOrElse(o.optInt("mode", 2)) { PermissionMode.ASK },
                    allowUserService = o.optBoolean("allowUserService", true),
                    handoffTarget = o.optString("handoffTarget", ""),
                    logEnabled = o.optBoolean("logEnabled", false),
                    note = o.optString("note", ""),
                ))
            }
        }
    }

    private fun writeConfigs(map: Map<Int, AppConfig>): String = JSONArray().apply {
        map.values.forEach { c ->
            put(JSONObject()
                .put("uid", c.uid)
                .put("mode", c.mode.ordinal)
                .put("allowUserService", c.allowUserService)
                .put("handoffTarget", c.handoffTarget)
                .put("logEnabled", c.logEnabled)
                .put("note", c.note))
        }
    }.toString()

    private fun parseLogs(raw: String): List<CallRecord> {
        val array = JSONArray(raw)
        return buildList {
            for (i in 0 until array.length()) {
                val o = array.getJSONObject(i)
                add(CallRecord(
                    o.getLong("id"),
                    o.getInt("uid"),
                    o.getLong("time"),
                    if (o.optInt("kind", 0) == 1) CallKind.COMMAND else CallKind.API,
                    o.getString("detail"),
                ))
            }
        }
    }

    private fun writeLogs(list: List<CallRecord>): String = JSONArray().apply {
        list.forEach { r ->
            put(JSONObject()
                .put("id", r.id)
                .put("uid", r.uid)
                .put("time", r.time)
                .put("kind", r.kind.ordinal)
                .put("detail", r.detail))
        }
    }.toString()
}
