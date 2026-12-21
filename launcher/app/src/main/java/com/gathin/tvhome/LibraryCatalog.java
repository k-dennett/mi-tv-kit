package com.gathin.tvhome;

import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ChangedPackages;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Retain only launch targets and text between openings, never resources, views or package trees. */
final class LibraryCatalog {
    static final class Entry {
        final ComponentName component;
        final String pkg, label;
        final long installed;
        final int icon;

        Entry(PackageManager pm, ResolveInfo info) {
            pkg = info.activityInfo.packageName;
            component = new ComponentName(pkg, info.activityInfo.name);
            icon = info.getIconResource();
            String name;
            try { name = Cards.cleanLabel(String.valueOf(info.loadLabel(pm)), pkg); }
            catch (RuntimeException unavailable) { name = pkg; }
            label = name;
            long time;
            try { time = pm.getPackageInfo(pkg, 0).firstInstallTime; }
            catch (PackageManager.NameNotFoundException | RuntimeException unavailable) { time = 0; }
            installed = time;
        }

        Drawable loadIcon(PackageManager pm) {
            try {
                Drawable image = icon == 0 ? null : pm.getDrawable(pkg, icon, null);
                return image != null ? image : pm.getActivityIcon(component);
            } catch (PackageManager.NameNotFoundException | RuntimeException unavailable) {
                return null;
            }
        }
    }

    final List<Entry> entries = new ArrayList<>();
    final Set<String> tv = new HashSet<>();
    private final int sequence;
    private final String language;
    private final Set<String> excluded;
    private static LibraryCatalog last;
    private static int revision;

    LibraryCatalog(int sequence, String language, Set<String> excluded) {
        this.sequence = sequence;
        this.language = language;
        this.excluded = new HashSet<>(excluded);
    }

    static synchronized void clear() {
        revision++;
        last = null;
    }

    boolean reusable(int currentSequence, String language, Set<String> excluded) {
        return sequence >= 0 && sequence == currentSequence && this.language.equals(language)
                && this.excluded.equals(excluded);
    }

    static LibraryCatalog read(PackageManager pm, String self, String language, Set<String> excluded) {
        LibraryCatalog previous;
        int started;
        synchronized (LibraryCatalog.class) {
            previous = last;
            started = revision;
        }
        int sequence = previous == null ? 0 : previous.sequence;
        // Also catches installations while neither activity had a receiver.
        try {
            ChangedPackages changes = pm.getChangedPackages(sequence);
            if (changes != null) sequence = changes.getSequenceNumber();
            if (previous != null && previous.reusable(sequence, language, excluded)) return previous;
        } catch (RuntimeException unavailable) {
            sequence = -1;
        }
        LibraryCatalog result = new LibraryCatalog(sequence, language, excluded);
        Set<String> seen = new HashSet<>();
        for (String category : new String[]{Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER}) {
            if (Thread.currentThread().isInterrupted()) return null;
            List<ResolveInfo> matches;
            try {
                matches = pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(category), 0);
            } catch (RuntimeException unavailable) {
                return new LibraryCatalog(-1, language, excluded);
            }
            for (ResolveInfo info : matches) {
                if (Thread.currentThread().isInterrupted()) return null;
                if (info.activityInfo == null || !info.activityInfo.exported) continue;
                String pkg = info.activityInfo.packageName;
                if (self.equals(pkg) || LibraryApps.excludedFromCatalog(excluded, pkg) || !seen.add(pkg)) continue;
                if (Intent.CATEGORY_LEANBACK_LAUNCHER.equals(category)) result.tv.add(pkg);
                result.entries.add(new Entry(pm, info));
            }
        }
        // An interrupted/obsolete load must not repopulate an invalidated catalogue.
        synchronized (LibraryCatalog.class) {
            if (sequence >= 0 && revision == started && last == previous
                    && !Thread.currentThread().isInterrupted()) last = result;
        }
        return result;
    }
}
