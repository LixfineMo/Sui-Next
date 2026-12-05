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

package rikka.sui.permission;

import static rikka.shizuku.ShizukuApiConstants.REQUEST_PERMISSION_REPLY_ALLOWED;
import static rikka.shizuku.ShizukuApiConstants.REQUEST_PERMISSION_REPLY_IS_ONETIME;
import static rikka.shizuku.ShizukuApiConstants.REQUEST_PERMISSION_REPLY_IS_SHELL;

import android.app.Application;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.PackageManagerHidden;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Binder;
import android.os.Bundle;
import android.os.IBinder;
import android.view.ContextThemeWrapper;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.PopupWindow;
import android.widget.TextView;
import androidx.core.content.res.ResourcesCompat;
import androidx.core.graphics.ColorUtils;
import com.google.android.material.color.DynamicColors;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.shape.CornerFamily;
import com.google.android.material.shape.MaterialShapeDrawable;
import com.google.android.material.shape.ShapeAppearanceModel;
import dev.rikka.tools.refine.Refine;
import java.util.Objects;
import rikka.sui.R;
import rikka.sui.ktx.HandlerKt;
import rikka.sui.ktx.ResourcesKt;
import rikka.sui.ktx.TextViewKt;
import rikka.sui.ktx.WindowKt;
import rikka.sui.util.AppLabel;
import rikka.sui.util.BridgeServiceClient;
import rikka.sui.util.Logger;
import rikka.sui.util.MiuixSmoothCardDrawable;
import rikka.sui.util.MiuixSquircleUtils;
import rikka.sui.util.MiuixTonalColors;
import rikka.sui.util.UserHandleCompat;
import rikka.sui.widget.MiuixBottomSheetLayout;

public class ConfirmationDialog {

    private static final IBinder TOKEN = new Binder();
    private static final Logger LOGGER = new Logger("SuiConfirmationDialog");

    private final Context context;
    private final Resources resources;
    private final LayoutInflater layoutInflater;
    private boolean monetEnabled = false;
    private final boolean materialUi;
    private final boolean isNight;

    @SuppressWarnings("deprecation")
    public ConfirmationDialog(Application application, Resources resources) {
        Configuration hostConfig = application.getResources().getConfiguration();
        resources.updateConfiguration(hostConfig, application.getResources().getDisplayMetrics());

        this.isNight = (hostConfig.uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        boolean selectedMaterial = false;
        try {
            int globalSettings = BridgeServiceClient.getGlobalSettings();
            selectedMaterial = (globalSettings & BridgeServiceClient.FLAG_UI_MATERIAL) != 0;
            this.monetEnabled = selectedMaterial
                    ? (globalSettings & BridgeServiceClient.FLAG_MATERIAL_DYNAMIC_DISABLED) == 0
                    : (globalSettings & BridgeServiceClient.FLAG_MONET_DISABLED) == 0;
        } catch (Throwable e) {
            LOGGER.e("getGlobalSettings failed in ConfirmationDialog", e);
        }
        this.materialUi = selectedMaterial;
        int themeRes = materialUi ? R.style.Theme_Sui_Material : R.style.Theme_Sui;

        Context wrappedContext = new ContextThemeWrapper(application, themeRes) {
            @Override
            public Resources getResources() {
                return resources;
            }

            @Override
            public ClassLoader getClassLoader() {
                return ConfirmationDialog.class.getClassLoader();
            }
        };

        if (monetEnabled) {
            wrappedContext = DynamicColors.wrapContextIfAvailable(wrappedContext);
        }

        this.context = wrappedContext;

        this.resources = resources;
        this.layoutInflater = LayoutInflater.from(this.context);
    }

    public void show(int requestUid, int requestPid, String requestPackageName, int requestCode) {
        HandlerKt.getMainHandler().post(() -> showInternal(requestUid, requestPid, requestPackageName, requestCode));
    }

    private void setResult(
            int requestUid, int requestPid, int requestCode, boolean allowed, boolean onetime, boolean isShell) {
        Bundle data = new Bundle();
        data.putBoolean(REQUEST_PERMISSION_REPLY_ALLOWED, allowed);
        data.putBoolean(REQUEST_PERMISSION_REPLY_IS_ONETIME, onetime);
        data.putBoolean(REQUEST_PERMISSION_REPLY_IS_SHELL, isShell);

        try {
            BridgeServiceClient.getService()
                    .dispatchPermissionConfirmationResult(requestUid, requestPid, requestCode, data);
        } catch (Throwable e) {
            LOGGER.e("dispatchPermissionConfirmationResult");
        }
    }

    @SuppressWarnings("deprecation")
    private void showInternal(int requestUid, int requestPid, String requestPackageName, int requestCode) {

        MiuixBottomSheetLayout sheetLayout = new MiuixBottomSheetLayout(context);

        SystemDialogRootView root = new SystemDialogRootView(context) {

            @Override
            public boolean onBackPressed() {
                sheetLayout.dismiss();
                return false;
            }

            @Override
            public void onClose() {
                setResult(requestUid, requestPid, requestCode, false, true, false);
            }
        };
        root.setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);

        View dimView = new View(context);
        int dimColor = isNight ? 0x99000000 : 0x4D000000;
        dimView.setBackgroundColor(dimColor);
        dimView.setAlpha(0f);
        root.addView(
                dimView,
                new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        root.addView(
                sheetLayout,
                new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        View view = layoutInflater.inflate(
                resources.getLayout(materialUi ? R.layout.material_confirmation_dialog : R.layout.confirmation_dialog),
                sheetLayout,
                false);
        ImageView icon = view.findViewById(android.R.id.icon);
        TextView title = view.findViewById(android.R.id.title);
        TextView heading = view.findViewById(R.id.dialog_heading);
        TextView blockButton = view.findViewById(R.id.block_button);
        View infoCard = view.findViewById(R.id.info_card);
        TextView packageName = view.findViewById(R.id.app_package);
        TextView uidText = view.findViewById(R.id.app_uid);
        TextView summary = view.findViewById(R.id.request_summary);
        TextView denyButton = view.findViewById(R.id.deny_button);
        TextView allowButton = view.findViewById(R.id.allow_button);
        ImageView allowArrow = view.findViewById(R.id.allow_arrow);
        View actionRow = view.findViewById(R.id.action_row);
        View actionContainer = view.findViewById(R.id.action_container);
        View choiceRow = view.findViewById(R.id.choice_row);
        TextView choiceBack = view.findViewById(R.id.choice_back);
        TextView choiceRoot = view.findViewById(R.id.choice_root);
        TextView choiceShell = view.findViewById(R.id.choice_shell);

        FrameLayout.LayoutParams lp =
                new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.gravity = Gravity.BOTTOM;
        sheetLayout.addView(view, lp);

        sheetLayout.setOnDimAlphaChange(alpha -> {
            dimView.setAlpha(alpha);
            return kotlin.Unit.INSTANCE;
        });
        sheetLayout.setOnDimAlphaAnimate((alpha, duration) -> {
            dimView.animate()
                    .alpha(alpha)
                    .setDuration(duration)
                    .setInterpolator(new DecelerateInterpolator(1.5f))
                    .start();
            return kotlin.Unit.INSTANCE;
        });
        sheetLayout.setOnDismissRequest(() -> {
            root.dismiss();
            return kotlin.Unit.INSTANCE;
        });

        root.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(View v) {
                sheetLayout.show();
            }

            @Override
            public void onViewDetachedFromWindow(View v) {}
        });

        String label = requestPackageName;
        Drawable appIcon = null;
        int userId = UserHandleCompat.getUserId(requestUid);
        PackageManager pm = context.getPackageManager();
        try {
            ApplicationInfo ai = Objects.requireNonNull(Refine.<PackageManagerHidden>unsafeCast(pm))
                    .getApplicationInfoAsUser(
                            requestPackageName, PackageManagerHidden.MATCH_UNINSTALLED_PACKAGES, userId);
            label = AppLabel.getAppLabel(ai, context);
            appIcon = ai.loadIcon(pm);
        } catch (Throwable e) {
            LOGGER.e("getApplicationInfoAsUser");
        }

        if (appIcon != null) {
            icon.setImageDrawable(appIcon);
        } else {
            icon.setImageDrawable(ResourcesCompat.getDrawable(resources, R.drawable.ic_su_24, context.getTheme()));
        }
        title.setText(label);
        heading.setText(resources.getString(R.string.grant_dialog_heading));
        blockButton.setText(resources.getString(R.string.grant_dialog_block));
        blockButton.setTextColor(ColorStateList.valueOf(isNight ? 0xFFFF8A80 : 0xFFC62828));
        packageName.setText(requestPackageName);
        uidText.setText("UID " + requestUid);
        summary.setText(resources.getString(R.string.grant_dialog_summary));
        denyButton.setText(resources.getString(R.string.grant_dialog_deny));
        allowButton.setText(resources.getString(R.string.grant_dialog_choose_always));
        choiceRoot.setText(resources.getString(R.string.grant_dialog_choose_root));
        choiceShell.setText(resources.getString(R.string.grant_dialog_choose_shell));

        float density = context.getResources().getDisplayMetrics().density;
        int primaryColor = ResourcesKt.resolveColor(context.getTheme(), androidx.appcompat.R.attr.colorPrimary);
        int btnColor = resources.getColor(R.color.miuix_button_bg_color, context.getTheme());
        int sheetColor = resources.getColor(R.color.miuix_bottom_sheet_bg_color, context.getTheme());

        if (materialUi) {
            float corner = 28f * density;
            ShapeAppearanceModel shape = ShapeAppearanceModel.builder()
                    .setTopLeftCorner(CornerFamily.ROUNDED, corner)
                    .setTopRightCorner(CornerFamily.ROUNDED, corner)
                    .build();
            MaterialShapeDrawable sheetBackground = new MaterialShapeDrawable(shape);
            sheetColor = MaterialColors.getColor(view,
                    com.google.android.material.R.attr.colorSurfaceContainerHigh, sheetColor);
            sheetBackground.setFillColor(ColorStateList.valueOf(sheetColor));
            view.setBackground(sheetBackground);
            primaryColor = MaterialColors.getColor(view,
                    androidx.appcompat.R.attr.colorPrimary, primaryColor);
            btnColor = MaterialColors.getColor(view,
                    com.google.android.material.R.attr.colorSecondaryContainer, btnColor);
            androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(view, (v, insets) -> {
                int navigationBar =
                        insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.navigationBars()).bottom;
                v.setPadding(
                        v.getPaddingLeft(),
                        v.getPaddingTop(),
                        v.getPaddingRight(),
                        Math.max((int) (12f * density), navigationBar + (int) (8f * density)));
                return insets;
            });
        } else {
            if (monetEnabled) {
                int accent = MaterialColors.getColor(context, androidx.appcompat.R.attr.colorAccent, primaryColor);
                MiuixTonalColors.Palette palette = MiuixTonalColors.fromAccent(accent, isNight);
                sheetColor = palette.surfaceContainerHigh;
                primaryColor = palette.primary;
                btnColor = isNight
                        ? ColorUtils.blendARGB(sheetColor, primaryColor, 0.20f)
                        : ColorUtils.blendARGB(sheetColor, primaryColor, 0.10f);
            }
            float dynamicRadiusPx = MiuixSquircleUtils.INSTANCE.getBottomCornerRadius(context) + 12f * density;
            view.setBackground(new MiuixSmoothCardDrawable(dynamicRadiusPx, sheetColor, true));

            androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(view, (v, insets) -> {
                androidx.core.graphics.Insets navBars =
                        insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.navigationBars());
                v.setPadding(
                        v.getPaddingLeft(),
                        v.getPaddingTop(),
                        v.getPaddingRight(),
                        (int) Math.max(12f * density, navBars.bottom + 8f * density));
                return insets;
            });
        }

        float r = 16f * density;
        int onSurface = isNight ? 0xFFF5F5F5 : 0xFF1A1A1A;
        int softPrimary = ColorUtils.blendARGB(btnColor, primaryColor, isNight ? 0.30f : 0.20f);

        GradientDrawable cardBg = new GradientDrawable();
        cardBg.setColor(btnColor);
        cardBg.setCornerRadius(20f * density);
        infoCard.setBackground(cardBg);

        GradientDrawable denyBg = new GradientDrawable();
        denyBg.setColor(softPrimary);
        denyBg.setCornerRadius(r);
        denyButton.setBackground(denyBg);
        denyButton.setTextColor(onSurface);

        GradientDrawable allowBg = new GradientDrawable();
        allowBg.setColor(primaryColor);
        allowBg.setCornerRadii(new float[]{r, r, 0, 0, 0, 0, r, r});
        allowButton.setBackground(allowBg);
        allowButton.setTextColor(Color.WHITE);

        GradientDrawable arrowBg = new GradientDrawable();
        arrowBg.setColor(primaryColor);
        arrowBg.setCornerRadii(new float[]{0, 0, r, r, r, r, 0, 0});
        allowArrow.setBackground(arrowBg);
        allowArrow.setColorFilter(Color.WHITE);

        choiceBack.setBackground(null);
        choiceBack.setTextColor(primaryColor);
        choiceBack.setText("<");

        GradientDrawable choiceRootBg = new GradientDrawable();
        choiceRootBg.setColor(softPrimary);
        choiceRootBg.setCornerRadius(r);
        choiceRoot.setBackground(choiceRootBg);
        choiceRoot.setTextColor(onSurface);

        GradientDrawable choiceShellBg = new GradientDrawable();
        choiceShellBg.setColor(primaryColor);
        choiceShellBg.setCornerRadius(r);
        choiceShell.setBackground(choiceShellBg);
        choiceShell.setTextColor(Color.WHITE);

        final int menuSurfaceColor = sheetColor;

        // onetimeChoice[0] 决定 Root / Shell 是「始终方式」还是「仅允许本次操作」。
        final boolean[] choiceShown = { false };
        final boolean[] onetimeChoice = { false };
        final Runnable[] revealChoice = new Runnable[1];
        final Runnable[] resetChoice = new Runnable[1];
        revealChoice[0] = () -> {
            if (choiceShown[0]) return;
            choiceShown[0] = true;
            int width = actionContainer.getWidth();
            if (width <= 0) width = view.getWidth();
            actionRow.animate()
                    .translationX(-width)
                    .alpha(0f)
                    .setDuration(250)
                    .setInterpolator(new DecelerateInterpolator(1.5f))
                    .withEndAction(() -> actionRow.setVisibility(View.INVISIBLE))
                    .start();
            choiceRow.setVisibility(View.VISIBLE);
            choiceRow.setAlpha(0f);
            choiceRow.setTranslationX(width * 0.6f);
            choiceRow.animate()
                    .translationX(0f)
                    .alpha(1f)
                    .setDuration(300)
                    .setInterpolator(new DecelerateInterpolator(1.5f))
                    .start();
        };
        resetChoice[0] = () -> {
            if (!choiceShown[0]) return;
            choiceShown[0] = false;
            actionRow.setVisibility(View.VISIBLE);
            actionRow.animate()
                    .translationX(0f)
                    .alpha(1f)
                    .setDuration(250)
                    .setInterpolator(new DecelerateInterpolator(1.5f))
                    .start();
            choiceRow.animate()
                    .alpha(0f)
                    .translationX(choiceRow.getWidth() * 0.6f)
                    .setDuration(220)
                    .setInterpolator(new DecelerateInterpolator(1.5f))
                    .withEndAction(() -> {
                        choiceRow.setVisibility(View.INVISIBLE);
                        choiceRow.setAlpha(1f);
                        choiceRow.setTranslationX(0f);
                    })
                    .start();
        };

        blockButton.setOnClickListener(v -> {
            if (sheetLayout.isDismissing()) return;
            setResult(requestUid, requestPid, requestCode, false, false, false);
            sheetLayout.dismiss();
        });
        denyButton.setOnClickListener(v -> {
            if (sheetLayout.isDismissing()) return;
            setResult(requestUid, requestPid, requestCode, false, true, false);
            sheetLayout.dismiss();
        });
        allowButton.setOnClickListener(v -> {
            if (sheetLayout.isDismissing()) return;
            onetimeChoice[0] = false;
            revealChoice[0].run();
        });
        allowArrow.setOnClickListener(v -> {
            if (sheetLayout.isDismissing()) return;
            showOneTimeMenu(allowArrow, menuSurfaceColor, () -> {
                onetimeChoice[0] = true;
                revealChoice[0].run();
            });
        });
        choiceBack.setOnClickListener(v -> resetChoice[0].run());
        choiceRoot.setOnClickListener(v -> {
            if (sheetLayout.isDismissing()) return;
            setResult(requestUid, requestPid, requestCode, true, onetimeChoice[0], false);
            sheetLayout.dismiss();
        });
        choiceShell.setOnClickListener(v -> {
            if (sheetLayout.isDismissing()) return;
            setResult(requestUid, requestPid, requestCode, true, onetimeChoice[0], true);
            sheetLayout.dismiss();
        });

        TextViewKt.applyCountdown(blockButton, 1, null, 0);
        TextViewKt.applyCountdown(denyButton, 1, null, 0);
        TextViewKt.applyCountdown(allowButton, 1, null, 0);

        view.setAlpha(0f);
        view.setScaleX(0.96f);
        view.setScaleY(0.96f);
        view.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(300)
                .setInterpolator(new DecelerateInterpolator(1.5f))
                .start();

        infoCard.setAlpha(0f);
        infoCard.setTranslationX(24f * density);
        infoCard.animate()
                .alpha(1f)
                .translationX(0f)
                .setStartDelay(60)
                .setDuration(280)
                .setInterpolator(new DecelerateInterpolator(1.5f))
                .start();

        actionRow.setAlpha(0f);
        actionRow.setTranslationY(16f * density);
        actionRow.animate()
                .alpha(1f)
                .translationY(0f)
                .setStartDelay(100)
                .setDuration(280)
                .setInterpolator(new DecelerateInterpolator(1.5f))
                .start();

        WindowManager.LayoutParams attr = new WindowManager.LayoutParams();
        attr.width = ViewGroup.LayoutParams.MATCH_PARENT;
        attr.height = ViewGroup.LayoutParams.MATCH_PARENT;
        attr.flags =
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN;
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            attr.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        }
        attr.type = WindowManager.LayoutParams.TYPE_SYSTEM_DIALOG;
        attr.token = TOKEN;
        attr.format = PixelFormat.TRANSLUCENT;
        WindowKt.setPrivateFlags(
                attr, WindowKt.getPrivateFlags(attr) | WindowKt.getSYSTEM_FLAG_HIDE_NON_SYSTEM_OVERLAY_WINDOWS());

        root.show(attr);
    }

    private void showOneTimeMenu(View anchor, int surfaceColor, Runnable onChoose) {
        float d = context.getResources().getDisplayMetrics().density;
        TextView item = new TextView(context);
        item.setText(resources.getString(R.string.grant_dialog_choose_once));
        item.setTextSize(14f);
        item.setTextColor(isNight ? 0xFFF5F5F5 : 0xFF1A1A1A);
        int padH = (int) (18 * d);
        int padV = (int) (12 * d);
        item.setPadding(padH, padV, padH, padV);

        GradientDrawable bg = new GradientDrawable();
        bg.setColor(surfaceColor);
        bg.setCornerRadius(16f * d);
        item.setBackground(bg);

        PopupWindow popup = new PopupWindow(
                item, ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, true);
        popup.setOutsideTouchable(true);
        popup.setElevation(8f * d);
        item.setOnClickListener(x -> {
            popup.dismiss();
            onChoose.run();
        });

        item.setAlpha(0f);
        item.setScaleX(0.92f);
        item.setScaleY(0.92f);
        item.measure(
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        int menuHeight = item.getMeasuredHeight();
        int yOff = -(anchor.getHeight() + menuHeight + (int) (10 * d));
        popup.showAsDropDown(anchor, -(int) (36 * d), yOff, Gravity.END);
        item.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(180)
                .setInterpolator(new DecelerateInterpolator(1.5f))
                .start();
    }
}
