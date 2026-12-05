/*
 * This file is part of Sui.
 *
 * Sui is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * Copyright (c) 2026 Sui-Next Contributors
 */

package rikka.sui.server;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ConcurrentHashMap;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Per-uid configuration, global service configuration and call log written by the Sui-Next manager.
 *
 * Files live under {@code <filesPath>/sui_next/} so they survive reboots and module upgrades.
 * onTransact reads these values on every call, so a write-through in-memory cache is used to
 * avoid disk I/O on the binder hot path.
 */
public final class SuiNextExtras {

    public static final String KEY_USER_SERVICE = "allowUserService";
    public static final String KEY_HANDOFF = "handoffTarget";
    public static final String KEY_LOG = "logEnabled";
    public static final String KEY_NOTE = "note";

    public static final String KEY_DEFAULT_MODE = "defaultMode";
    public static final String KEY_USER_SERVICE_TIMEOUT = "userServiceTimeout";
    public static final String KEY_PERMISSION_TIMEOUT = "permissionTimeout";
    public static final String KEY_LOG_LEVEL = "logLevel";
    public static final String KEY_RESTART_ON_CHANGE = "restartOnChange";
    public static final String KEY_UPDATE_CHANNEL = "updateChannel";

    private static final String DIR_NAME = "sui_next";
    private static final String EXTRA_PREFIX = "uid_";
    private static final String EXTRA_SUFFIX = ".json";
    private static final String CALLS_FILE = "calls.log";
    private static final String SERVICE_CONFIG_FILE = "service_config.json";
    private static final String HANDOFF_UIDS_FILE = "handoff_uids.json";
    private static final long MAX_CALL_BYTES = 256 * 1024L;

    private static final ConcurrentHashMap<Integer, JSONObject> EXTRA_CACHE = new ConcurrentHashMap<>();
    private static volatile JSONObject SERVICE_CACHE = null;
    private static final ConcurrentHashMap<String, Integer> HANDOFF_UID_CACHE = new ConcurrentHashMap<>();
    private static volatile java.util.Map<String, int[]> HANDOFF_INDEX = null;
    private static volatile long HANDOFF_INDEX_CHECKED_AT = 0L;
    private static final int[] EMPTY_UIDS = new int[0];

    private SuiNextExtras() {}

    private static File rootDir() {
        String path = SuiService.getFilesPath();
        if (path == null || path.isEmpty()) {
            path = "/data/adb/sui";
        }
        return new File(path, DIR_NAME);
    }

    private static File extraFile(int uid) {
        return new File(rootDir(), EXTRA_PREFIX + uid + EXTRA_SUFFIX);
    }

    private static File callsFile() {
        return new File(rootDir(), CALLS_FILE);
    }

    private static File serviceConfigFile() {
        return new File(rootDir(), SERVICE_CONFIG_FILE);
    }

    private static void ensureDir() {
        File dir = rootDir();
        if (!dir.isDirectory()) {
            // noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
        }
    }

    private static String readFile(File file) {
        if (!file.isFile()) {
            return "";
        }
        try (FileInputStream in = new FileInputStream(file)) {
            byte[] buffer = new byte[(int) Math.min(file.length(), 1024 * 1024L)];
            int read = in.read(buffer);
            return read <= 0 ? "" : new String(buffer, 0, read, StandardCharsets.UTF_8);
        } catch (IOException e) {
            return "";
        }
    }

    private static void writeFile(File file, String content, boolean append) {
        ensureDir();
        try (FileOutputStream out = new FileOutputStream(file, append)) {
            out.write(content.getBytes(StandardCharsets.UTF_8));
            out.flush();
        } catch (IOException e) {
            ServerConstants.LOGGER.w(e, "write %s", file.getAbsolutePath());
        }
    }

    private static JSONObject parse(String raw) {
        if (raw == null || raw.isEmpty()) {
            return new JSONObject();
        }
        try {
            return new JSONObject(raw);
        } catch (JSONException e) {
            return new JSONObject();
        }
    }

    public static String getExtra(int uid) {
        return extraObject(uid).toString();
    }

    public static synchronized void setExtra(int uid, String json) {
        JSONObject value = parse(json);
        EXTRA_CACHE.put(uid, value);
        writeFile(extraFile(uid), value.toString(), false);
        HANDOFF_INDEX = null;
        HANDOFF_INDEX_CHECKED_AT = 0L;
    }

    private static synchronized java.util.Map<String, int[]> handoffIndex() {
        long now = System.currentTimeMillis();
        java.util.Map<String, int[]> index = HANDOFF_INDEX;
        // root / shell 是两个进程，靠定时重建感知对端写入的 extra 文件。
        if (index != null && now - HANDOFF_INDEX_CHECKED_AT < 100) return index;
        HANDOFF_INDEX_CHECKED_AT = now;
        java.util.Map<String, java.util.Set<Integer>> byTarget = new java.util.HashMap<>();
        File[] files = rootDir().listFiles();
        if (files != null) {
            for (File file : files) {
                String name = file.getName();
                if (!name.startsWith(EXTRA_PREFIX) || !name.endsWith(EXTRA_SUFFIX)) continue;
                int uid;
                try {
                    uid = Integer.parseInt(
                            name.substring(EXTRA_PREFIX.length(), name.length() - EXTRA_SUFFIX.length()));
                } catch (NumberFormatException e) {
                    continue;
                }
                addHandoffIndex(byTarget, uid, parse(readFile(file)));
            }
        }
        for (java.util.Map.Entry<Integer, JSONObject> entry : EXTRA_CACHE.entrySet()) {
            addHandoffIndex(byTarget, entry.getKey(), entry.getValue());
        }
        java.util.Map<String, int[]> out = new java.util.HashMap<>();
        for (java.util.Map.Entry<String, java.util.Set<Integer>> entry : byTarget.entrySet()) {
            int[] uids = new int[entry.getValue().size()];
            int i = 0;
            for (int uid : entry.getValue()) uids[i++] = uid;
            out.put(entry.getKey(), uids);
        }
        HANDOFF_INDEX = out;
        return out;
    }

    private static void addHandoffIndex(
            java.util.Map<String, java.util.Set<Integer>> byTarget, int uid, JSONObject extra) {
        String target = extra.optString(KEY_HANDOFF, "");
        if (target.isEmpty()) return;
        byTarget.computeIfAbsent(target, k -> new java.util.LinkedHashSet<>()).add(uid);
    }

    /** 返回把 Binder 移交到该包名的源 UID 列表。 */
    public static int[] handoffSourceUidsForPackage(String targetPackage) {
        if (targetPackage == null || targetPackage.isEmpty()) return EMPTY_UIDS;
        int[] uids = handoffIndex().get(targetPackage);
        return uids == null ? EMPTY_UIDS : uids;
    }

    /** 目标应用 attach 时登记 包名 -> uid，供 system_server 路由同步使用。 */
    public static synchronized void rememberHandoffUid(String packageName, int uid) {
        if (packageName == null || packageName.isEmpty() || uid < 0) return;
        HANDOFF_UID_CACHE.put(packageName, uid);
        JSONObject o = new JSONObject();
        for (java.util.Map.Entry<String, Integer> entry : HANDOFF_UID_CACHE.entrySet()) {
            try {
                o.put(entry.getKey(), entry.getValue());
            } catch (JSONException ignored) {
            }
        }
        writeFile(new File(rootDir(), HANDOFF_UIDS_FILE), o.toString(), false);
    }

    public static synchronized java.util.Map<String, Integer> knownHandoffUids() {
        if (HANDOFF_UID_CACHE.isEmpty()) {
            JSONObject o = parse(readFile(new File(rootDir(), HANDOFF_UIDS_FILE)));
            java.util.Iterator<String> keys = o.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                HANDOFF_UID_CACHE.put(key, o.optInt(key, -1));
            }
        }
        return new java.util.HashMap<>(HANDOFF_UID_CACHE);
    }

    private static JSONObject extraObject(int uid) {
        JSONObject cached = EXTRA_CACHE.get(uid);
        if (cached != null) {
            return cached;
        }
        JSONObject parsed = parse(readFile(extraFile(uid)));
        EXTRA_CACHE.put(uid, parsed);
        return parsed;
    }

    public static boolean isUserServiceAllowed(int uid) {
        return extraObject(uid).optBoolean(KEY_USER_SERVICE, true);
    }

    public static boolean isLogEnabled(int uid) {
        return logLevel() >= 2 || extraObject(uid).optBoolean(KEY_LOG, false);
    }

    public static String getServiceConfig() {
        return serviceObject().toString();
    }

    public static void setServiceConfig(String json) {
        JSONObject value = parse(json);
        SERVICE_CACHE = value;
        writeFile(serviceConfigFile(), value.toString(), false);
    }

    private static JSONObject serviceObject() {
        JSONObject cached = SERVICE_CACHE;
        if (cached != null) {
            return cached;
        }
        JSONObject parsed = parse(readFile(serviceConfigFile()));
        SERVICE_CACHE = parsed;
        return parsed;
    }

    private static int serviceInt(String key, int defaultValue) {
        return serviceObject().optInt(key, defaultValue);
    }

    /** 默认权限标志，与 SuiConfig.FLAG_* 位定义一致。 */
    public static int defaultModeFlags() {
        return serviceInt(KEY_DEFAULT_MODE, 0) & SuiConfig.MASK_PERMISSION;
    }

    public static long permissionTimeoutMs() {
        return Math.max(1, serviceInt(KEY_PERMISSION_TIMEOUT, 300)) * 1000L;
    }

    public static long userServiceTimeoutMs() {
        return Math.max(1, serviceInt(KEY_USER_SERVICE_TIMEOUT, 300)) * 1000L;
    }

    /** 0 = 安静（不写调用日志），1 = 常规（按应用开关），2 = 详细（全量）。 */
    public static int logLevel() {
        return serviceInt(KEY_LOG_LEVEL, 1);
    }

    /** 权限变更后是否由服务端 force-stop 应用进程。默认关闭。 */
    public static boolean restartOnChange() {
        return serviceObject().optBoolean(KEY_RESTART_ON_CHANGE, false);
    }

    /** 状态由 zygisk_state.sh 按 Zygisk 实际注入结果写入模块目录。 */
    public static boolean zygoteInjected() {
        String path = SuiService.getFilesPath();
        if (path == null) return false;
        try {
            File f = new File(path, "zygote_injected");
            return f.isFile() && "1".equals(readFile(f).trim());
        } catch (Throwable e) {
            return false;
        }
    }

    /** One line: time|uid|api-name */
    public static synchronized void appendCall(int uid, String api) {
        if (logLevel() == 0) {
            return;
        }
        File file = callsFile();
        if (file.isFile() && file.length() > MAX_CALL_BYTES) {
            String tail = readFile(file);
            int cut = tail.indexOf('\n', Math.max(0, tail.length() / 2));
            writeFile(file, cut > 0 ? tail.substring(cut + 1) : "", false);
        }
        String safe = api == null ? "" : api.replace('|', '/').replace('\n', ' ');
        writeFile(file, System.currentTimeMillis() + "|" + uid + "|" + safe + "\n", true);
    }

    public static synchronized String readCalls() {
        return readFile(callsFile());
    }

    public static synchronized void clearAll() {
        File dir = rootDir();
        File[] files = dir.listFiles();
        if (files != null) {
            for (File file : files) {
                String name = file.getName();
                boolean isExtra = name.startsWith(EXTRA_PREFIX) && name.endsWith(EXTRA_SUFFIX);
                if (isExtra || name.equals(CALLS_FILE) || name.equals(SERVICE_CONFIG_FILE)
                        || name.equals(HANDOFF_UIDS_FILE)) {
                    // noinspection ResultOfMethodCallIgnored
                    file.delete();
                }
            }
        }
        EXTRA_CACHE.clear();
        SERVICE_CACHE = null;
        HANDOFF_UID_CACHE.clear();
        HANDOFF_INDEX = null;
        HANDOFF_INDEX_CHECKED_AT = 0L;
    }

    public static synchronized void clearCalls(int uid) {
        String raw = readCalls();
        if (raw.isEmpty()) {
            return;
        }
        StringBuilder kept = new StringBuilder();
        for (String line : raw.split("\n")) {
            if (line.isEmpty()) {
                continue;
            }
            String[] parts = line.split("\\|", 3);
            if (parts.length == 3 && parts[1].equals(String.valueOf(uid))) {
                continue;
            }
            kept.append(line).append('\n');
        }
        writeFile(callsFile(), kept.toString(), false);
    }
}
