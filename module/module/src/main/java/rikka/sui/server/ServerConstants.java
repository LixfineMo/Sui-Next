/*
 * This file is part of Sui.
 *
 * Sui is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * Copyright (c) 2021-2026 Sui Contributors
 */

package rikka.sui.server;

import rikka.sui.util.Logger;

public class ServerConstants {

    public static final Logger LOGGER = new Logger("SuiServer");

    public static final int BINDER_TRANSACTION_getApplications = 10001;
    public static final int BINDER_TRANSACTION_showManagement = 10002;
    public static final int BINDER_TRANSACTION_openApk = 10003;
    public static final int BINDER_TRANSACTION_SEND_SHORTCUT_BROADCAST = 10004;
    public static final int BINDER_TRANSACTION_REQUEST_PINNED_SHORTCUT_FROM_UI = 10005;
    public static final int BINDER_TRANSACTION_BATCH_UPDATE_UNCONFIGURED = 10006;
    public static final int BINDER_TRANSACTION_setGlobalSettings = 10007;
    public static final int BINDER_TRANSACTION_getGlobalSettings = 10008;
    public static final int BINDER_TRANSACTION_getShortcutToken = 10009;
    public static final int BINDER_TRANSACTION_requestPermissionFromShell = 10010;
    public static final int BINDER_TRANSACTION_reloadShellConfig = 10011;
    public static final int BINDER_TRANSACTION_registerUserServiceProcess = 10012;
    public static final int BINDER_TRANSACTION_updateGlobalSettings = 10013;

    /** Sui-Next 扩展：见 {@link SuiNextExtras}。 */
    public static final int BINDER_TRANSACTION_setAppExtra = 10014;
    public static final int BINDER_TRANSACTION_getAppExtra = 10015;
    public static final int BINDER_TRANSACTION_getCallLogs = 10016;
    public static final int BINDER_TRANSACTION_clearCallLogs = 10017;
    public static final int BINDER_TRANSACTION_clearAllExtras = 10018;
    public static final int BINDER_TRANSACTION_setNextServiceConfig = 10019;
    public static final int BINDER_TRANSACTION_getNextServiceConfig = 10020;
    public static final int BINDER_TRANSACTION_onetimeShellGrant = 10021;
    public static final int BINDER_TRANSACTION_getAllPermissionFlags = 10022;
    public static final int BINDER_TRANSACTION_setPermissionFlags = 10023;
    public static final int BINDER_TRANSACTION_refreshHandoff = 10024;
    public static final int BINDER_TRANSACTION_getServerUid = 10025;
    public static final int BINDER_TRANSACTION_getZygoteState = 10026;

    public static String describeTransaction(int code) {
        switch (code) {
            case 2: return "getVersion";
            case 3: return "getUid";
            case 4: return "checkPermission";
            case 7: return "newProcess";
            case 8: return "getSELinuxContext";
            case 9: return "getSystemProperty";
            case 10: return "setSystemProperty";
            case 11: return "addUserService";
            case 12: return "removeUserService";
            case 14: return "requestPermission";
            case 15: return "checkSelfPermission";
            case 16: return "shouldShowRequestPermissionRationale";
            case 17: return "attachApplication";
            case 100: return "exit";
            case 101: return "attachUserService";
            case 103: return "isHidden";
            case 105: return "getFlagsForUid";
            case 106: return "updateFlagsForUid";
            case 10022: return "getAllPermissionFlags";
            case 10023: return "setPermissionFlags";
            case 10024: return "refreshHandoff";
            default: return "transact(" + code + ")";
        }
    }
}
