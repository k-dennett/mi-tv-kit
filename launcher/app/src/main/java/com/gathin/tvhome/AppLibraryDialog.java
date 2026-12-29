package com.gathin.tvhome;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.LruCache;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.core.view.OneShotPreDrawListener;
import androidx.dynamicanimation.animation.FloatPropertyCompat;
import androidx.dynamicanimation.animation.SpringAnimation;
import androidx.dynamicanimation.animation.SpringForce;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.gathin.tvhome.LibraryCatalog.Entry;

import java.text.Collator;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/** On-demand installed-app picker. Uses the launcher's glass resources; no backdrop capture or blur. */
final class AppLibraryDialog {
    private final Handler main = new Handler(Looper.getMainLooper());
    private final PanelTasks tasks = new PanelTasks(main::post);
    private PanelTasks.Job scan;
    private final LruCache<String, Drawable> icons;
    private final Map<ImageView, PanelTasks.Job> loading = new HashMap<>();
    private final Rect rect = new Rect();
    private final Runnable dismissed;
    private boolean closed;
    /** Only the latest load fills the catalogue, and it shows the popup if an opening is waiting. */
    private final LibraryLoads loads = new LibraryLoads();
    private final Activity activity;
    private final Predicate<String> onHome;
    private final Runnable changed;
    private final LinearLayout panel;
    private final boolean reducedMotion;
    private final boolean selectionMode;
    /** library_ok_opens without app_library_selection: OK opens every app, Add to Home is in the hold menu. */
    private final boolean okOpens;
    private final boolean animations;
    private final boolean rtl;
    private TextView instructions, catalogTitle, catalogCount;
    private final int kitColumns;
    private boolean editing, saving;
    private AlertDialog confirm;
    private LibraryCatalog loaded;
    private int totalApps;
    final PopupWindow popup;
    private final float density;
    private final Typeface typeface;
    private List<Entry> apps = new ArrayList<>();
    private String selectedPackage;
    private int selectedPosition;
    private int selectedOffset;
    private long catalogTime;
    private PopupWindow actionPopup;
    private RecyclerView catalog;
    private FrameLayout shelf;
    private GlassView highlight;
    private SpringAnimation spring;
    private float scrollOffset;
    private boolean highlightShown;
    private final int catalogWidth;

    private void stopHighlight() {
        if (spring != null) spring.cancel();
        if (catalog != null) {
            catalog.stopScroll();
            catalog.setAdapter(null);
        }
        catalog = null;
        highlightShown = false;
    }

    private void highlight(View card, boolean animate) {
        if (highlight == null || card.getParent() == null) return;
        rect.set(0, 0, card.getWidth(), card.getHeight());
        shelf.offsetDescendantRectToMyCoords(card, rect);
        ViewGroup.LayoutParams lp = highlight.getLayoutParams();
        int width = rect.width() + dp(12), height = rect.height() + dp(12);
        if (lp.width != width || lp.height != height) {
            lp.width = width;
            lp.height = height;
            highlight.setLayoutParams(lp);
        }
        highlight.setTranslationY(rect.top - dp(6));
        float x = rect.left - dp(6) + scrollOffset;
        if (!highlightShown || !animate || !animations) {
            spring.cancel();
            highlight.setTranslationX(x - scrollOffset);
        } else spring.animateToFinalPosition(x);
        highlightShown = true;
        highlight.setAlpha(1f);
    }

    private GradientDrawable surface(int color, int radius) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(color);
        bg.setCornerRadius(dp(radius));
        bg.setStroke(dp(1), 0x18FFFFFF);
        return bg;
    }

    private void resize(int width, int height) {
        popup.setWidth(width);
        popup.setHeight(height);
        if (popup.isShowing()) popup.update(width, height);
    }

    /** Packages omitted from the catalogue by the launcher defaults or the active theme. */
    private final Set<String> excludedApps;

    AppLibraryDialog(Activity activity, boolean animations, boolean reducedMotion, boolean selectionMode, boolean okOpens, Predicate<String> onHome, Runnable changed, Runnable dismissed, Set<String> excludedApps, int kitColumns) {
        this.activity = activity;
        this.kitColumns = kitColumns;
        this.animations = animations;
        this.rtl = activity.getResources().getBoolean(R.bool.rtl_app_grid);
        this.reducedMotion = reducedMotion;
        this.selectionMode = selectionMode;
        this.okOpens = okOpens && !selectionMode;
        this.onHome = onHome;
        this.changed = changed;
        this.dismissed = dismissed;
        this.excludedApps = excludedApps;
        density = activity.getResources().getDisplayMetrics().density;
        typeface = UiFont.get(activity, R.string.font_medium);
        panel = new LinearLayout(activity);
        panel.setLayoutDirection(rtl ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(12), dp(8), dp(12), dp(12));
        panel.setBackgroundResource(R.drawable.glass_panel);
        View decor = activity.getWindow().getDecorView();
        catalogWidth = Math.min(dp(800), Math.max(dp(200), decor.getWidth() - dp(64)));
        icons = new LruCache<>(LibraryApps.iconSlots(catalogWidth - dp(44), dp(144)));
        int width = catalogWidth;
        int height = dp(280);
        NightMode.bind(panel);
        popup = new PopupWindow(panel, width, height, true);
        popup.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        popup.setOutsideTouchable(true);
        // Fade the window once its first frame is ready, without redrawing the catalogue on each step.
        popup.setAnimationStyle(Motion.panelFade(animations, reducedMotion));
        popup.setOnDismissListener(this::release);
    }

    private void release() {
        if (closed) return;
        closed = true;
        if (confirm != null) confirm.dismiss();
        tasks.close();
        main.removeCallbacksAndMessages(null);
        dismissActions();
        stopHighlight();
        loading.clear();
        icons.evictAll();
        dismissed.run();
    }

    void close() {
        if (popup.isShowing()) popup.dismiss();
        else release(); // Back while still loading.
    }

    void show() {
        load(true);
    }

    private void reveal() {
        popup.showAtLocation(activity.getWindow().getDecorView(), Gravity.CENTER, 0, 0);
        View container = panel.getRootView();
        if (container.getLayoutParams() instanceof WindowManager.LayoutParams) {
            WindowManager.LayoutParams params = (WindowManager.LayoutParams) container.getLayoutParams();
            params.flags |= WindowManager.LayoutParams.FLAG_DIM_BEHIND;
            params.dimAmount = 0.55f;
            activity.getWindowManager().updateViewLayout(container, params);
        }
    }

    private record Contents(LibraryCatalog catalog, Set<String> visible) {}
    private Set<String> tvPackages;

    void refresh() {
        if (confirm != null) confirm.dismiss();
        LibraryCatalog.clear();
        for (PanelTasks.Job job : loading.values()) job.cancel();
        loading.clear();
        icons.evictAll();
        load(false);
    }

    private void load(boolean reveal) {
        if (closed) return;
        dismissActions();
        if (scan != null) scan.cancel();
        int load = loads.start(reveal);
        Context context = activity.getApplicationContext();
        LibraryPanelActivity host = activity instanceof LibraryPanelActivity panelHost ? panelHost : null;
        Config profile = host == null ? null : host.config;
        String language = activity.getResources().getConfiguration().getLocales().toLanguageTags();
        scan = tasks.submit(() -> {
            LibraryCatalog data = LibraryCatalog.read(context.getPackageManager(),
                    context.getPackageName(), language, excludedApps);
            if (data == null || Thread.currentThread().isInterrupted()) return null;
            // Shortcut choices and order can change independently of the installed packages.
            Set<String> visible = profile == null ? null : KitShelf.fromLibrary(context, profile, data);
            return new Contents(data, visible);
        }, result -> {
            if (result == null || !loads.isLatest(load)) return;
            if (host != null) host.visible = result.visible;
            tvPackages = result.catalog.tv;
            saving = false;
            if (editing && loaded == result.catalog && catalog != null) {
                refreshEdits();
                return;
            }
            loaded = result.catalog;
            fill(new ArrayList<>(result.catalog.entries));
            if (loads.takeReveal()) reveal();
        });
    }

    private void fill(List<Entry> catalogue) {
        totalApps = catalogue.size();
        apps = catalogue;
        Map<String, Boolean> home = new HashMap<>();
        for (Entry app : apps) {
            String pkg = app.pkg;
            home.put(pkg, onHome.test(pkg));
        }
        catalogTime = System.currentTimeMillis();
        Collator collator = Collator.getInstance();
        apps.sort((a, b) -> {
            String pa = a.pkg, pb = b.pkg;
            if (selectionMode) return LibraryApps.compareCatalog(home.get(pa), a.label, pa,
                    home.get(pb), b.label, pb, collator);
            int priority = LibraryApps.comparePriority(home.get(pa), a.installed,
                    home.get(pb), b.installed, catalogTime);
            if (priority != 0) return priority;
            int byLabel = collator.compare(a.label, b.label);
            return byLabel != 0 ? byLabel : pa.compareTo(pb);
        });
        showCatalog();
    }

    private void unbindIcon(ImageView icon) {
        PanelTasks.Job job = loading.remove(icon);
        if (job != null) job.cancel();
        icon.setImageDrawable(null);
    }

    private record Icon(Drawable drawable, Bitmap thumbnail) {}

    private void bindIcon(ImageView icon, Entry app, int position) {
        unbindIcon(icon);
        Drawable cached = icons.get(app.pkg);
        int side = dp(60);
        boolean preview = kitColumns > 0 && LibraryCatalog.previewSlot(position, side);
        LibraryCatalog source = loaded;
        if (cached == null && preview) {
            Bitmap bitmap = source.preview(app.pkg, side);
            if (bitmap != null) cached = new BitmapDrawable(activity.getResources(), bitmap);
        }
        if (cached != null) {
            icon.setImageDrawable(cached);
            return;
        }
        PackageManager pm = activity.getApplicationContext().getPackageManager();
        loading.put(icon, tasks.submit(() -> {
            Drawable image = app.loadIcon(pm);
            Bitmap thumbnail = preview ? LibraryCatalog.thumbnail(image, side) : null;
            return new Icon(image, thumbnail);
        }, result -> {
            loading.remove(icon);
            if (source != loaded) return;
            Drawable shown = result.drawable();
            if (result.thumbnail() != null) {
                source.remember(app.pkg, result.thumbnail());
                shown = new BitmapDrawable(activity.getResources(), result.thumbnail());
            }
            if (shown == null) shown = activity.getDrawable(R.drawable.ic_apps);
            if (shown != null) icons.put(app.pkg, shown);
            icon.setImageDrawable(shown);
        }));
    }

    private void heading(String text) {
        TextView title = text(text, 18, 0xFFFFFFFF);
        title.setMaxLines(1);
        title.setEllipsize(TextUtils.TruncateAt.END);
        title.setPadding(dp(12), dp(10), dp(12), dp(8));
        panel.addView(title, new LinearLayout.LayoutParams(-1, -2));
    }

    /** Reuse translated actions instead of shipping another hint in every locale. */
    private String hint(boolean home) {
        if (editing) return activity.getString(home ? R.string.kit_edit_remove : R.string.kit_edit_add);
        if (selectionMode) return activity.getString(android.R.string.ok) + ": "
                + activity.getString(home ? R.string.library_remove_shortcut : R.string.library_add_home);
        return activity.getString(home || okOpens ? R.string.library_hint_open : R.string.library_hint_add);
    }

    private void showCatalog() {
        stopHighlight();
        resize(catalogWidth, dp(280));
        panel.removeAllViews();
        LinearLayout header = new LinearLayout(activity);
        header.setBaselineAligned(false);
        header.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(12), dp(4), dp(8), dp(4));
        TextView title = text(activity.getString(R.string.app_library), 22, Color.WHITE);
        catalogTitle = title;
        header.addView(title, new LinearLayout.LayoutParams(0, dp(36), 1));
        title.setGravity(Gravity.CENTER_VERTICAL | (rtl ? Gravity.RIGHT : Gravity.LEFT));
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        TextView count = text(activity.getResources().getQuantityString(
                R.plurals.library_app_count, totalApps, totalApps), 13, 0xA6FFFFFF);
        catalogCount = count;
        count.setSingleLine(true);
        if (editing) updateEditHeader();
        header.addView(count, new LinearLayout.LayoutParams(-2, -2));
        // The launcher has no global supportsRtl: explicitly mirror this horizontal row.
        if (rtl) {
            header.removeView(count);
            header.addView(count, 0);
            count.setPadding(0, 0, dp(12), 0);
        }
        panel.addView(header, new LinearLayout.LayoutParams(-1, dp(44)));
        instructions = text(hint(false), 13, 0xBBFFFFFF);
        instructions.setSingleLine(true);
        instructions.setEllipsize(TextUtils.TruncateAt.END);
        instructions.setPadding(dp(12), 0, dp(12), dp(6));
        panel.addView(instructions, new LinearLayout.LayoutParams(-1, dp(26)));
        panel.setFocusableInTouchMode(apps.isEmpty());
        if (apps.isEmpty()) {
            instructions.setVisibility(View.GONE);
            heading(activity.getString(R.string.library_empty));
            panel.setFocusableInTouchMode(true);
            panel.requestFocus();
            return;
        }
        shelf = new FrameLayout(activity);
        // The glass uses physical x coordinates; only the catalogue mirrors its item order.
        shelf.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        shelf.setClipChildren(false);
        RecyclerView list = new RecyclerView(activity);
        list.setLayoutDirection(rtl ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
        catalog = list;
        list.setLayoutManager(new LinearLayoutManager(activity, RecyclerView.HORIZONTAL, false) {
            @Override protected boolean isLayoutRTL() { return rtl; }
        });
        list.setItemAnimator(null);
        list.setHasFixedSize(true);
        list.setOverScrollMode(View.OVER_SCROLL_NEVER);
        list.setClipToPadding(false);
        list.setPadding(dp(10), dp(8), dp(10), dp(8));
        list.setAdapter(new Catalog());
        shelf.addView(list, new FrameLayout.LayoutParams(-1, -1));
        highlight = new GlassView(activity, null);
        highlight.setRadius(dp(20));
        highlight.setAlpha(0f);
        highlight.setFocusable(false);
        highlight.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        // Use the same rounding as highlight() to avoid a second layout on first focus.
        shelf.addView(highlight, new FrameLayout.LayoutParams(dp(132) + dp(12), dp(170) + dp(12)));
        scrollOffset = 0;
        spring = new SpringAnimation(highlight, new FloatPropertyCompat<View>("libraryScrollX") {
            @Override public float getValue(View view) { return view.getTranslationX() + scrollOffset; }
            @Override public void setValue(View view, float value) { view.setTranslationX(value - scrollOffset); }
        });
        if (reducedMotion) Motion.reduce(spring);
        else spring.setSpring(new SpringForce().setStiffness(260f).setDampingRatio(0.58f));
        list.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override public void onScrolled(@NonNull RecyclerView rv, int dx, int dy) {
                scrollOffset += dx;
                highlight.setTranslationX(highlight.getTranslationX() - dx);
            }
        });
        panel.addView(shelf, new LinearLayout.LayoutParams(-1, 0, 1));
        int position = Math.min(selectedPosition, apps.size() - 1);
        for (int i = 0; i < apps.size(); i++) {
            if (apps.get(i).pkg.equals(selectedPackage)) { position = i; break; }
        }
        ((LinearLayoutManager) list.getLayoutManager()).scrollToPositionWithOffset(position, selectedOffset);
        final int target = position;
        instructions.setText(hint(onHome.test(apps.get(target).pkg)));
        OneShotPreDrawListener.add(list, () -> {
            if (catalog != list || !popup.isShowing()) return;
            RecyclerView.ViewHolder holder = list.findViewHolderForAdapterPosition(target);
            if (holder != null) holder.itemView.requestFocus();
            View focused = list.getFocusedChild();
            if (focused != null) highlight(focused, false);
        });
    }

    private void dismissActions() {
        PopupWindow menu = actionPopup;
        actionPopup = null;
        if (menu != null) menu.dismiss();
    }

    private void restoreCardFocus() {
        if (catalog == null || !popup.isShowing()) return;
        catalog.post(() -> {
            if (catalog == null || !popup.isShowing() || actionPopup != null) return;
            RecyclerView.ViewHolder holder = catalog.findViewHolderForAdapterPosition(selectedPosition);
            if (holder != null) holder.itemView.requestFocus();
        });
    }

    private void changeHome(Entry app, boolean add) {
        if (closed || saving || confirm != null) return;
        if (add && kitColumns > 0) {
            KitShelf.Addition action = KitShelf.addition(homeCount(), kitColumns, KitOptions.extraRows(activity));
            if (action == KitShelf.Addition.FULL) {
                NightMode.toast(activity, R.string.kit_row_full, Toast.LENGTH_LONG).show();
                return;
            }
            if (action == KitShelf.Addition.CONFIRM) {
                dismissActions();
                confirm = new AlertDialog.Builder(activity)
                        .setTitle(activity.getString(R.string.kit_replace_title, app.label))
                        .setMessage(R.string.kit_replace_message)
                        .setNegativeButton(android.R.string.cancel, null)
                        .setPositiveButton(R.string.library_add_home, (dialog, which) -> {
                            if (!closed && apps.contains(app)) saveShortcut(app, true);
                        }).create();
                confirm.setOnDismissListener(dialog -> {
                    confirm = null;
                    restoreCardFocus();
                });
                NightMode.show(confirm);
                return;
            }
        }
        saveShortcut(app, add);
    }

    private int homeCount() {
        int count = 0;
        for (Entry app : apps) if (onHome.test(app.pkg)) count++;
        return count;
    }

    private void updateEditHeader() {
        catalogTitle.setText(R.string.kit_edit_home);
        catalogCount.setText(activity.getString(R.string.kit_edit_count, homeCount(),
                KitShelf.capacity(kitColumns, KitOptions.extraRows(activity))));
    }

    private void refreshEdits() {
        if (closed || catalog == null) return;
        updateEditHeader();
        instructions.setText(hint(onHome.test(selectedPackage)));
        // Only membership changed. Keep the row, the focused card, its artwork and the scroll position.
        RecyclerView.Adapter<?> adapter = catalog.getAdapter();
        if (adapter != null) adapter.notifyItemRangeChanged(0, apps.size(), Boolean.TRUE);
    }

    private void saveShortcut(Entry app, boolean add) {
        if (!LibraryApps.save(activity, app.pkg, add)) {
            NightMode.toast(activity, R.string.library_save_failed, Toast.LENGTH_LONG).show();
            return;
        }
        if (add) KitOptions.prefs(activity).edit().putString("last_shortcut", app.pkg).apply();
        if (editing) {
            changed.run();
            if (activity instanceof LibraryPanelActivity) {
                saving = true;
                load(false);
            } else refreshEdits();
            return;
        }
        if (selectionMode) {
            updateSelectionFocus(app, add);
            changed.run();
            if (activity instanceof LibraryPanelActivity) load(false);
            else fill(new ArrayList<>(apps));
            return;
        }
        selectedOffset = 0;
        if (add && catalog != null) {
            RecyclerView.ViewHolder holder = catalog.findViewHolderForAdapterPosition(selectedPosition);
            if (holder != null) {
                View card = holder.itemView;
                RecyclerView.LayoutParams params = (RecyclerView.LayoutParams) card.getLayoutParams();
                selectedOffset = rtl
                        ? catalog.getWidth() - catalog.getPaddingRight()
                            - catalog.getLayoutManager().getDecoratedRight(card) - params.rightMargin
                        : catalog.getLayoutManager().getDecoratedLeft(card)
                            - params.leftMargin - catalog.getPaddingLeft();
            }
            // Advance through missing shortcuts instead of following the newly checked app
            // into the Home group. Preserve its screen slot when the catalogue is rebuilt.
            int next = LibraryApps.nextFocus(selectedPosition, apps.size(),
                    index -> !onHome.test(apps.get(index).pkg));
            if (next >= 0) {
                selectedPackage = apps.get(next).pkg;
                selectedPosition = next;
            }
        }
        dismissActions();
        changed.run();
        load(false);
    }

    private void updateSelectionFocus(Entry app, boolean add) {
        int position = apps.indexOf(app);
        int next = add ? -1 : LibraryApps.nextAfterRemoval(position, apps.size());
        selectedOffset = 0;
        if (!add && catalog != null) {
            RecyclerView.ViewHolder holder = catalog.findViewHolderForAdapterPosition(position);
            if (holder != null) {
                View card = holder.itemView;
                RecyclerView.LayoutParams params = (RecyclerView.LayoutParams) card.getLayoutParams();
                selectedOffset = rtl
                        ? catalog.getWidth() - catalog.getPaddingRight()
                            - catalog.getLayoutManager().getDecoratedRight(card) - params.rightMargin
                        : catalog.getLayoutManager().getDecoratedLeft(card)
                            - params.leftMargin - catalog.getPaddingLeft();
            }
        }
        selectedPackage = next >= 0 ? apps.get(next).pkg : app.pkg;
    }

    private void open(Entry app) {
        close();
        Intent intent = new Intent(Intent.ACTION_MAIN).setComponent(app.component);
        // TV apps keep the leanback launch intent, so an app already running resumes instead of restarting.
        if (tvPackages.contains(app.pkg)) intent.addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        try { activity.startActivity(intent); }
        catch (ActivityNotFoundException | SecurityException e) {
            NightMode.toast(activity, activity.getString(R.string.cant_open, app.label), Toast.LENGTH_SHORT).show();
        }
    }

    private void showActions(Entry app, View anchor) {
        dismissActions();
        selectedPackage = app.pkg;
        String pkg = selectedPackage;
        if (spring != null) spring.cancel();
        View menuPanel = activity.getLayoutInflater().inflate(R.layout.popup_inputs, panel, false);
        LinearLayout rows = menuPanel.findViewById(R.id.rows);
        NightMode.bind(menuPanel);
        PopupWindow menu = new PopupWindow(menuPanel, dp(220), ViewGroup.LayoutParams.WRAP_CONTENT, true);
        actionPopup = menu;
        menu.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        menu.setOutsideTouchable(true);
        menu.setAnimationStyle(0);
        menu.setElevation(0f);
        menu.setOnDismissListener(() -> {
            if (actionPopup == menu) actionPopup = null;
            restoreCardFocus();
        });
        addAction(rows, R.string.library_open, () -> open(app));
        boolean home = onHome.test(pkg);
        addAction(rows, home ? R.string.library_remove_shortcut : R.string.library_add_home,
                () -> changeHome(app, !home));
        if (kitColumns > 0) addAction(rows, R.string.kit_edit_home, () -> {
            editing = true;
            dismissActions();
            refreshEdits();
        });
        Intent info = SystemSettings.appInfo(activity, pkg);
        if (info != null) addAction(rows, R.string.library_app_info, () -> {
            close();
            try {
                activity.startActivity(info);
            } catch (ActivityNotFoundException | SecurityException e) {
                NightMode.toast(activity, activity.getString(R.string.cant_open, app.label), Toast.LENGTH_SHORT).show();
            }
        });
        int menuWidth = dp(220);
        for (int i = 0; i < rows.getChildCount(); i++) {
            TextView title = rows.getChildAt(i).findViewById(R.id.title);
            menuWidth = Math.max(menuWidth, (int) Math.ceil(title.getPaint().measureText(title.getText().toString())) + dp(58));
            title.setEllipsize(TextUtils.TruncateAt.END);
        }
        menuWidth = Math.min(menuWidth, panel.getWidth() - dp(24));
        menu.setWidth(menuWidth);
        menuPanel.measure(View.MeasureSpec.makeMeasureSpec(menuWidth, View.MeasureSpec.EXACTLY), View.MeasureSpec.UNSPECIFIED);
        int[] location = new int[2];
        anchor.getLocationOnScreen(location);
        int[] panelLocation = new int[2];
        panel.getLocationOnScreen(panelLocation);
        Rect screen = new Rect(panelLocation[0], panelLocation[1],
                panelLocation[0] + panel.getWidth(), panelLocation[1] + panel.getHeight());
        int x = Math.max(screen.left + dp(12), Math.min(location[0] + anchor.getWidth() - dp(12), screen.right - menuWidth - dp(12)));
        int y = Math.max(screen.top + dp(12), Math.min(location[1] + dp(8), screen.bottom - menuPanel.getMeasuredHeight() - dp(12)));
        menuPanel.setAlpha(0f);
        menuPanel.setPivotY(0f);
        menuPanel.setScaleY(0.92f);
        menuPanel.setTranslationY(-dp(8));
        menu.showAtLocation(activity.getWindow().getDecorView(), Gravity.TOP | Gravity.START, x, y);
        menuPanel.animate().alpha(1f).scaleY(1f).translationY(0f).setDuration(reducedMotion ? Motion.REDUCED_MS : 220)
                .setInterpolator(new android.view.animation.DecelerateInterpolator(1.6f)).start();
        rows.getChildAt(0).requestFocus();
    }

    private void addAction(LinearLayout rows, int label, Runnable action) {
        View row = activity.getLayoutInflater().inflate(R.layout.item_input, rows, false);
        ((TextView) row.findViewById(R.id.title)).setText(label);
        row.setFocusableInTouchMode(true);
        row.findViewById(R.id.icon).setVisibility(View.GONE);
        row.findViewById(R.id.dot).setVisibility(View.GONE);
        row.findViewById(R.id.status).setVisibility(View.GONE);
        row.setOnClickListener(v -> action.run());
        GoFeedback.bind(row, 13f);
        rows.addView(row);
        row.setOnKeyListener((v, key, event) -> {
            int index = rows.indexOfChild(v);
            return event.getAction() == KeyEvent.ACTION_DOWN && (key == KeyEvent.KEYCODE_DPAD_LEFT
                    || key == KeyEvent.KEYCODE_DPAD_RIGHT || key == KeyEvent.KEYCODE_DPAD_UP && index == 0
                    || key == KeyEvent.KEYCODE_DPAD_DOWN && index == rows.getChildCount() - 1);
        });
    }

    private TextView text(String value, int size, int color) {
        TextView view = new TextView(activity);
        view.setText(value);
        view.setTextDirection(rtl ? View.TEXT_DIRECTION_RTL : View.TEXT_DIRECTION_FIRST_STRONG);
        view.setGravity(rtl ? Gravity.RIGHT : Gravity.LEFT);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setTypeface(typeface);
        view.setLetterSpacing(0.01f);
        view.setIncludeFontPadding(false);
        return view;
    }

    private int dp(int value) { return Math.round(value * density); }

    /** The catalogue reserves a fixed square. An arriving icon only changes its pixels. */
    private static final class CatalogIcon extends ImageView {
        private boolean replacing;

        CatalogIcon(Context context) { super(context); }

        @Override public void setImageDrawable(Drawable image) {
            ViewGroup.LayoutParams size = getLayoutParams();
            replacing = isLaidOut() && size != null && size.width > 0 && size.height > 0;
            try {
                super.setImageDrawable(image);
            } finally {
                replacing = false;
            }
        }

        @Override public void requestLayout() {
            if (!replacing) super.requestLayout();
        }
    }

    private final class Catalog extends RecyclerView.Adapter<Row> {
        @NonNull @Override public Row onCreateViewHolder(@NonNull ViewGroup parent, int type) {
            FrameLayout row = new FrameLayout(activity);
            RecyclerView.LayoutParams params = new RecyclerView.LayoutParams(dp(132), dp(170));
            params.setMargins(dp(6), dp(2), dp(6), dp(2));
            row.setLayoutParams(params);
            row.setPadding(dp(10), dp(12), dp(10), dp(10));
            row.setFocusableInTouchMode(true);
            row.setClickable(true);
            GoFeedback.bind(row, 18f);
            LinearLayout content = new LinearLayout(activity);
            content.setOrientation(LinearLayout.VERTICAL);
            content.setGravity(Gravity.CENTER_HORIZONTAL);
            row.addView(content, new FrameLayout.LayoutParams(-1, -1));
            ImageView icon = new CatalogIcon(activity);
            icon.setId(R.id.icon);
            icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
            content.addView(icon, new LinearLayout.LayoutParams(dp(60), dp(60)));
            TextView name = text("", 15, Color.WHITE);
            name.setId(R.id.title);
            name.setGravity(Gravity.CENTER);
            name.setMaxLines(2);
            LinearLayout.LayoutParams nameParams = new LinearLayout.LayoutParams(-1, dp(44));
            nameParams.topMargin = dp(10);
            content.addView(name, nameParams);
            TextView status = text("", 11, 0xBBFFFFFF);
            status.setId(R.id.status);
            status.setGravity(Gravity.CENTER);
            status.setMaxLines(2);
            content.addView(status, new LinearLayout.LayoutParams(-1, -2));
            View check = new View(activity);
            check.setId(R.id.dot);
            FrameLayout.LayoutParams badge = new FrameLayout.LayoutParams(dp(18), dp(18), Gravity.TOP | Gravity.END);
            badge.setMargins(0, dp(2), dp(2), 0);
            row.addView(check, badge);
            return new Row(row);
        }
        @Override public void onViewRecycled(@NonNull Row holder) {
            unbindIcon(holder.itemView.findViewById(R.id.icon));
        }
        @Override public void onBindViewHolder(@NonNull Row holder, int position) {
            Entry app = apps.get(position);
            String pkg = app.pkg;
            bindIcon(holder.itemView.findViewById(R.id.icon), app, position);
            TextView name = holder.itemView.findViewById(R.id.title);
            name.setText(app.label);
            name.setEllipsize(TextUtils.TruncateAt.END);
            membership(holder, app);
            holder.itemView.setOnClickListener(v -> {
                boolean onHomeNow = onHome.test(pkg);
                if (LibraryApps.okOpens(selectionMode || editing, okOpens, onHomeNow)) open(app);
                else changeHome(app, !onHomeNow);
            });
            holder.itemView.setOnLongClickListener(selectionMode ? null : v -> {
                if (!editing) showActions(app, v);
                return true;
            });
            holder.itemView.setOnFocusChangeListener((v, focused) -> {
                if (focused) {
                    selectedPackage = pkg;
                    String hint = hint(onHome.test(pkg));
                    if (!TextUtils.equals(instructions.getText(), hint)) instructions.setText(hint);
                    // Some remotes deliver the initial focus after the first draw.
                    boolean moving = highlightShown;
                    v.post(() -> {
                        if ((moving || !highlightShown) && v.hasFocus() && catalog != null
                                && v.getParent() == catalog) highlight(v, moving);
                    });
                    int index = holder.getBindingAdapterPosition();
                    if (index != RecyclerView.NO_POSITION) selectedPosition = index;
                }
            });
            holder.itemView.setOnKeyListener((v, key, event) -> {
                int index = holder.getBindingAdapterPosition();
                return event.getAction() == KeyEvent.ACTION_DOWN && (key == KeyEvent.KEYCODE_DPAD_UP
                        || key == KeyEvent.KEYCODE_DPAD_DOWN
                        || (rtl ? key == KeyEvent.KEYCODE_DPAD_RIGHT : key == KeyEvent.KEYCODE_DPAD_LEFT) && index == 0
                        || (rtl ? key == KeyEvent.KEYCODE_DPAD_LEFT : key == KeyEvent.KEYCODE_DPAD_RIGHT) && index == apps.size() - 1);
            });
        }
        @Override public void onBindViewHolder(@NonNull Row holder, int position, @NonNull List<Object> payloads) {
            if (payloads.isEmpty()) onBindViewHolder(holder, position);
            else membership(holder, apps.get(position));
        }

        private void membership(Row holder, Entry app) {
            TextView status = holder.itemView.findViewById(R.id.status);
            boolean home = onHome.test(app.pkg);
            boolean recent = !editing && !selectionMode && LibraryApps.recent(app.installed, catalogTime);
            status.setText(home ? R.string.library_on_home : recent ? R.string.library_recent : R.string.library_add_home);
            status.setTextColor(home ? 0xFF98E9C6 : 0xFFD8E4F5);
            status.setVisibility(home || editing || !okOpens ? View.VISIBLE : View.INVISIBLE);
            holder.itemView.setBackground(surface(home ? 0x2575BBA4 : 0x0CFFFFFF, 18));
            holder.itemView.setContentDescription(app.label + ", " + (home
                    ? activity.getString(R.string.library_on_home) : hint(false)));
            View check = holder.itemView.findViewById(R.id.dot);
            check.getLayoutParams().width = dp(home ? 18 : 8);
            check.getLayoutParams().height = dp(home ? 18 : 8);
            if (home) check.setBackgroundResource(R.drawable.library_check);
            else check.setBackground(surface(0xFF70D9A0, 8));
            check.setVisibility(home || recent ? View.VISIBLE : View.GONE);
        }

        @Override public int getItemCount() { return apps.size(); }
    }

    private static final class Row extends RecyclerView.ViewHolder {
        Row(View view) { super(view); }
    }
}
