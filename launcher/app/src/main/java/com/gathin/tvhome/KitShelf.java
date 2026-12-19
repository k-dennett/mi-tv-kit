package com.gathin.tvhome;

import android.content.ComponentName;
import android.content.Context;
import android.content.pm.ResolveInfo;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Admission to the two visible rows. Never change the recovery launcher or load overflow artwork. */
final class KitShelf {
    static final String PREVIOUS = "com.gathin.tvhome";

    static boolean enabled(Config c) {
        return c.appLibrary && c.dockRow && c.dockApps.size() == 6 && c.appKeys.contains("284:library");
    }

    static boolean eligible(String pkg, String self, Set<String> tv, Set<String> hidden,
                            Set<String> added, Set<String> removed) {
        return !PREVIOUS.equals(pkg) && !self.equals(pkg)
                && LibraryApps.visible(tv.contains(pkg), hidden.contains(pkg), added.contains(pkg), removed.contains(pkg));
    }

    static int extraRows(int count, int columns) { return count > columns ? 1 : 0; }

    private static String key(ResolveInfo app) {
        return new ComponentName(app.activityInfo.packageName, app.activityInfo.name).flattenToShortString();
    }

    static int priority(String pkg, Integer rank, List<String> favorites, Set<String> added, int cols) {
        if (rank != null && rank < cols) return rank;
        if (rank == null && favorites.contains(pkg)) return cols + favorites.indexOf(pkg);
        if (added.contains(pkg)) return 64;
        if (rank != null) return 128 + rank;
        return Integer.MAX_VALUE;
    }

    // An explicit selection can replace the last overflow slot, never a first-row favorite.
    static <T> void trim(List<T> list, int limit, T preferred) {
        if (list.size() <= limit) return;
        boolean promote = preferred != null && list.indexOf(preferred) >= limit;
        list.subList(limit, list.size()).clear();
        if (promote) list.set(limit - 1, preferred);
    }

    static void limit(Context ctx, List<ResolveInfo> apps, Map<String, Integer> ranks,
                      List<String> favorites, Set<String> added, int cols) {
        Set<String> unique = new HashSet<>();
        apps.removeIf(a -> !unique.add(a.activityInfo.packageName));
        int limit = cols * (KitOptions.on(ctx, KitOptions.SECOND) ? 2 : 1);
        if (apps.size() <= limit) return;
        apps.sort((a, b) -> {
            String pa = a.activityInfo.packageName, pb = b.activityInfo.packageName;
            int cmp = Integer.compare(priority(pa, ranks.get(key(a)), favorites, added, cols),
                    priority(pb, ranks.get(key(b)), favorites, added, cols));
            if (cmp == 0) cmp = Order.compare(ranks, key(a), key(b));
            return cmp != 0 ? cmp : pa.compareTo(pb);
        });
        String recent = KitOptions.prefs(ctx).getString("last_shortcut", "");
        ResolveInfo preferred = null;
        if (limit > cols && added.contains(recent)) {
            for (ResolveInfo a : apps) if (recent.equals(a.activityInfo.packageName)) preferred = a;
        }
        trim(apps, limit, preferred);
    }

    static Set<String> fromLibrary(Context ctx, Config cfg, List<ResolveInfo> all, Set<String> tv,
                                   Set<String> added, Set<String> removed) {
        Set<String> hidden = new HashSet<>(cfg.hiddenApps);
        List<ResolveInfo> eligible = new ArrayList<>();
        for (ResolveInfo a : all) {
            if (eligible(a.activityInfo.packageName, ctx.getPackageName(), tv, hidden, added, removed)) eligible.add(a);
        }
        if (enabled(cfg)) limit(ctx, eligible, Order.ranks(Order.load(Order.file(ctx)), cfg.dockApps),
                cfg.dockApps, added, cfg.columns);
        Set<String> visible = new HashSet<>();
        for (ResolveInfo a : eligible) visible.add(a.activityInfo.packageName);
        return visible;
    }

    private KitShelf() {}
}
