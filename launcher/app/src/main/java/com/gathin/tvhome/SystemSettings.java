package com.gathin.tvhome;

import android.app.Activity;
import android.content.ComponentName;
import android.content.ActivityNotFoundException;
import android.widget.Toast;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;

/** The standard settings intent, or, when nothing usable answers it, the first vendor settings entry
 *  from settings_fallback_components whose activity is installed (Xiaomi China, TCL / FFALCON, Fire OS), else the
 *  AOSP TV settings app's main screen where it is installed. */
final class SystemSettings {
    private static final String TV_SETTINGS = "com.android.tv.settings";

    private SystemSettings() {}

    /** Open a fresh page above the caller on Android TV. Launching with NEW_TASK can
     * bring back a whole stack of old Settings pages. Do not clear another app's task. */
    static void openPage(Activity caller, String action) {
        Intent page = intent(caller, action);
        try {
            ResolveInfo match = caller.getPackageManager().resolveActivity(page, PackageManager.MATCH_DEFAULT_ONLY);
            ActivityInfo info = match == null ? null : match.activityInfo;
            if (Build.VERSION.SDK_INT == Build.VERSION_CODES.P && info != null && info.exported
                    && info.launchMode == ActivityInfo.LAUNCH_MULTIPLE
                    && TV_SETTINGS.equals(info.packageName)) {
                page.setClassName(info.packageName, info.name);
            } else {
                page.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            }
            caller.startActivity(page);
        } catch (ActivityNotFoundException | SecurityException unavailable) {
            NightMode.toast(caller, R.string.not_available, Toast.LENGTH_SHORT).show();
        }
    }

    /** Both buttons open the same management page. No automatic downloads. */
    static void openPlayUpdates(Context context) {
        final String play = "com.android.vending";
        try {
            context.startActivity(new Intent("com.google.android.finsky.VIEW_MY_DOWNLOADS")
                    .setPackage(play).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return;
        } catch (ActivityNotFoundException | SecurityException unavailable) {
            // Some versions of Google Play only provide the regular TV entry point.
        }
        Intent fallback = OpenOnStart.intent(context.getPackageManager(), play);
        if (fallback != null) {
            try {
                context.startActivity(fallback.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                NightMode.toast(context, R.string.go_play_hint, Toast.LENGTH_LONG).show();
                return;
            } catch (ActivityNotFoundException | SecurityException unavailable) {
                // The store might have been disabled or replaced.
            }
        }
        NightMode.toast(context, R.string.go_play_missing, Toast.LENGTH_SHORT).show();
    }

    static Intent intent(Context context, String action) {
        PackageManager pm = context.getPackageManager();
        Intent standard = new Intent(action);
        if (hasPage(pm, standard)) return standard;
        Intent vendor = vendorIntent(context);
        if (vendor != null) return vendor;
        // Some firmware ships the AOSP TV settings app with no filter for the standard actions (HY300 Pro+
        // projector, rk3566, Android 14): open its main screen directly. Not a vendor entry, so the Settings
        // menu's "Native settings" row stays as it was.
        try {
            pm.getPackageInfo(TV_SETTINGS, 0);
            return new Intent().setClassName(TV_SETTINGS, TV_SETTINGS + ".MainSettings");
        } catch (PackageManager.NameNotFoundException e) {
            return standard;
        }
    }

    // Some exported activities return immediately without opening a page. Android TV 9
    // on Mi TV Stick resolves HOME_SETTINGS to EmptyStubActivity. Fire OS uses CTSDummy.
    static boolean usablePage(String className, boolean exported) {
        return exported && className != null && !className.isEmpty()
                && !className.endsWith(".EmptyStubActivity") && !className.contains("CTSDummy");
    }

    private static boolean hasPage(PackageManager pm, Intent intent) {
        ResolveInfo match = pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY);
        ActivityInfo info = match == null ? null : match.activityInfo;
        return info != null && usablePage(info.name, info.exported);
    }

    /** Only offer a Home picker when the system can open it directly. */
    static boolean hasHomePicker(Context context) {
        return hasPage(context.getPackageManager(), new Intent(Settings.ACTION_HOME_SETTINGS));
    }

    /** The first vendor settings entry from settings_fallback_components whose activity is installed, or null
     *  when none is. China-market firmware keeps pages the AOSP TV settings has no row for -
     *  Xiaomi's Account & Security, where the ADB switch lives - in the vendor's own settings app;
     *  MainActivity's Settings menu offers it as "Native settings" while one is installed. */
    static Intent vendorIntent(Context context) {
        PackageManager pm = context.getPackageManager();
        for (String value : context.getResources().getStringArray(R.array.settings_fallback_components)) {
            ComponentName component = ComponentName.unflattenFromString(value);
            if (component == null) continue;
            // Check the activity, not only its package: two TCL entries share com.tcl.settings.
            ActivityInfo info;
            try {
                info = pm.getActivityInfo(component, 0);
            } catch (PackageManager.NameNotFoundException e) {
                continue;
            }
            if (!usablePage(info.name, info.exported)) continue;
            return new Intent().setComponent(component);
        }
        return null;
    }

    /** The TV's App info page for pkg, or null where the firmware has none (CVTE's settings app, #1202). */
    static Intent appInfo(Context context, String pkg) {
        Intent info = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + pkg));
        return hasPage(context.getPackageManager(), info) ? info : null;
    }

    /**
     * The TV's display or picture settings. On Xiaomi sets, the AOSP DISPLAY_SETTINGS action resolves to
     * an empty stub in DroidTvSettings; prefer Xiaomi's own PictureActivity where installed.
     */
    static Intent displayIntent(Context context) {
        ComponentName xiaomi = new ComponentName(TV_SETTINGS,
                "com.xiaomi.mitv.settings.picture.PictureActivity");
        if (context.getPackageManager().resolveActivity(new Intent().setComponent(xiaomi), 0) != null) {
            return new Intent().setComponent(xiaomi);
        }
        return intent(context, Settings.ACTION_DISPLAY_SETTINGS);
    }
}
