/*
 * This file is part of Sui.
 *
 * Sui is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * Sui is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with Sui.  If not, see <https://www.gnu.org/licenses/>.
 *
 * Copyright (c) 2021-2026 Sui Contributors
 */
package rikka.sui;

import android.app.ActivityManager;
import android.app.Application;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.Resources;
import android.os.Build;
import android.os.Bundle;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import java.util.Objects;
import rikka.sui.app.AppActivity;
import rikka.sui.management.ManagementFragment;

public class SuiActivity extends AppActivity {

    private static final String MANAGER_PACKAGE = "rikka.suinext";
    private static final String APP_TITLE = "Sui-Next";

    public SuiActivity(Application application, Resources resources, ComponentName componentName) {
        super(application, resources, componentName);
    }

    private int resolveThemeColor(@androidx.annotation.AttrRes int attrRes) {
        android.util.TypedValue typedValue = new android.util.TypedValue();
        getTheme().resolveAttribute(attrRes, typedValue, true);
        return typedValue.data;
    }

    @Override
    @Deprecated
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        if (savedInstanceState != null) {
            savedInstanceState.remove("android:support:fragments");
            savedInstanceState.remove("android:fragments");
        }
        super.onCreate(savedInstanceState);

        setContentView(R.layout.main);
        setTitle(APP_TITLE);
        // 版本号直接跟随模块版本（由 version.properties 注入 ui 的 versionName）。
        Objects.requireNonNull(getSupportActionBar()).setSubtitle(BuildConfig.VERSION_NAME);

        if (getSupportFragmentManager().findFragmentById(R.id.fragment_container) == null) {
            getSupportFragmentManager()
                    .beginTransaction()
                    .replace(R.id.fragment_container, new ManagementFragment())
                    .commit();
        }
        invalidateOptionsMenu();

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU /*API33/A13*/) {
            ActivityManager.TaskDescription taskDescription = new ActivityManager.TaskDescription.Builder()
                    .setLabel(APP_TITLE)
                    .setPrimaryColor(resolveThemeColor(androidx.appcompat.R.attr.colorPrimary))
                    .build();
            setTaskDescription(taskDescription);
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P /*API28/A9*/) {
            setTaskDescription(new ActivityManager.TaskDescription(
                    APP_TITLE, 0, resolveThemeColor(androidx.appcompat.R.attr.colorPrimary)));
        } else {
            setTaskDescription(new ActivityManager.TaskDescription(APP_TITLE));
        }

        if (savedInstanceState == null) {
            showManagerSuggestionIfInstalled();
        }
    }

    private void showManagerSuggestionIfInstalled() {
        final Intent launch = getPackageManager().getLaunchIntentForPackage(MANAGER_PACKAGE);
        if (launch == null) {
            try {
                getPackageManager().getPackageInfo(MANAGER_PACKAGE, 0);
            } catch (PackageManager.NameNotFoundException ignored) {
                return;
            }
        }

        try {
            AlertDialog.Builder builder = new AlertDialog.Builder(this)
                    .setTitle(R.string.manager_detected_title)
                    .setMessage(R.string.manager_detected_message)
                    .setNegativeButton(R.string.manager_detected_stay, null);
            if (launch != null) {
                builder.setPositiveButton(R.string.manager_detected_open, (dialog, which) -> {
                    try {
                        startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                    } catch (Throwable ignored) {
                    }
                });
            }
            AlertDialog dialog = builder.create();
            // 系统按宿主包解析窗口动画，Sui 私有 style id 在 Settings 进程中不属于该包。
            if (dialog.getWindow() != null) {
                dialog.getWindow().setWindowAnimations(0);
            }
            dialog.show();
        } catch (Throwable ignored) {
        }
    }
}
