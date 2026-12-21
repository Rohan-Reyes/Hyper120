package com.custom.game120hz;

import android.app.Activity;
import android.app.Dialog;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * In-tab subpages: detail screens slide in from the right inside the page area (the glass bar stays),
 * with a glass back button; back / back gesture / re-tapping the tab pops them with a spring.
 * Screens outside the tab shell (setup guide, store page) fall back to a sheet.
 */
final class Subpages {
    /** What callers hold: show(), dismiss(), and a dismiss listener — same shape as the old sheets. */
    static final class Handle {
        private final Activity a;
        private final View content;
        private ScrollView page;
        private Dialog dialog;
        private Consumer<Object> onDismiss;
        private boolean shown, gone;

        Handle(Activity a, View content) { this.a = a; this.content = content; }

        void show() {
            if (shown) return;
            shown = true;
            Host h = host(a);
            if (h == null) {
                dialog = UiHelper.sheet(a, content);
                dialog.setOnDismissListener(d -> fireDismiss());
                dialog.show();
            } else {
                h.push(this);
            }
        }

        void dismiss() {
            if (dialog != null) { dialog.dismiss(); return; }
            Host h = host(a);
            if (h != null && page != null) h.pop(this);
        }

        void setOnDismissListener(Consumer<Object> l) { onDismiss = l; }

        void fireDismiss() {
            if (gone) return;
            gone = true;
            if (onDismiss != null) onDismiss.accept(this);
        }
    }

    /** Builds a subpage around content (not yet shown, like a Dialog). */
    static Handle page(Activity a, View content) { return new Handle(a, content); }

    /** Builds and shows. */
    static Handle open(Activity a, View content) {
        Handle h = new Handle(a, content);
        h.show();
        return h;
    }

    // ---------------------------------------------------------------- host

    interface Owner { Host subpageHost(); }

    static Host host(Activity a) {
        return a instanceof Owner ? ((Owner) a).subpageHost() : null;
    }

    static final class Host {
        private final Activity a;
        private final FrameLayout container;
        private final List<Handle> stack = new ArrayList<>();
        private View base;                  // the tab page under the stack
        private Handle pendingPop;          // a dismiss followed by a push in the same frame = replace
        private final Runnable onChange;

        Host(Activity a, FrameLayout container, Runnable onChange) {
            this.a = a;
            this.container = container;
            this.onChange = onChange;
        }

        boolean isEmpty() { return stack.isEmpty(); }

        void setBase(View v) { base = v; }

        private int dp(float v) { return UiHelper.dp(a, v); }

        void push(Handle h) {
            boolean replace = pendingPop != null && !stack.isEmpty() && stack.get(stack.size() - 1) == pendingPop;
            Handle replaced = replace ? pendingPop : null;
            pendingPop = null;

            LinearLayout col = new LinearLayout(a);
            col.setOrientation(LinearLayout.VERTICAL);
            View back = UiHelper.iconButton(a, R.drawable.ui_back, v -> h.dismiss());
            back.setBackground(UiHelper.ripple(a, UiHelper.glass(a, 22), 22));
            back.setContentDescription(a.getString(R.string.back));
            Motion.pressable(back, 0.9f);
            LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(dp(44), dp(44));
            bp.bottomMargin = dp(10);
            col.addView(back, bp);
            if (h.content.getParent() != null) ((ViewGroup) h.content.getParent()).removeView(h.content);
            col.addView(h.content, new LinearLayout.LayoutParams(-1, -2));

            ScrollView sv = new ScrollView(a);
            sv.setFillViewport(true);
            sv.setVerticalScrollBarEnabled(false);
            sv.setClipToPadding(false);
            sv.setBackground(new Glass.Ambient());   // opaque: the page underneath doesn't show through
            sv.addView(col);
            UiHelper.applyNotchSafePadding(a, sv, 16, 8, 66 + 12 + 28);
            sv.setOnScrollChangeListener((v, x, y, ox, oy) -> Glass.Light.I.poke());
            h.page = sv;
            container.addView(sv, new FrameLayout.LayoutParams(-1, -1));

            View under = stack.isEmpty() ? base : stack.get(stack.size() - 1).page;
            stack.add(h);
            if (replace) {   // re-render of the same screen: swap without animation
                stack.remove(replaced);
                container.removeView(replaced.page);
                replaced.gone = true;   // it's being rebuilt, not closed
            } else {
                float w = container.getWidth() > 0 ? container.getWidth() : a.getResources().getDisplayMetrics().widthPixels;
                sv.setTranslationX(w);
                sv.animate().translationX(0).setDuration(460).setInterpolator(Motion.SPRING_SOFT)
                    .setUpdateListener(an -> Glass.Light.I.poke()).start();
                if (under != null) {
                    under.animate().translationX(-w * 0.25f).alpha(0.6f).setDuration(420).setInterpolator(Motion.EASE_OUT)
                        .withEndAction(() -> { if (stack.contains(h)) under.setVisibility(View.INVISIBLE); }).start();
                }
            }
            onChange.run();
        }

        void pop(Handle h) {
            if (!stack.contains(h)) return;
            pendingPop = h;
            // Wait one frame: a push right after this dismiss means "re-render", not "close".
            container.post(() -> {
                if (pendingPop != h) return;
                pendingPop = null;
                finishPop(h, true);
            });
        }

        private void finishPop(Handle h, boolean animate) {
            int i = stack.indexOf(h);
            if (i < 0) return;
            stack.remove(i);
            View under = i == 0 ? base : stack.get(i - 1).page;
            if (i == stack.size() && under != null) {   // it was the top one: reveal what's under it
                under.setVisibility(View.VISIBLE);
                under.animate().translationX(0).alpha(1f).setDuration(380).setInterpolator(Motion.EASE_OUT).start();
            }
            ScrollView sv = h.page;
            if (animate) {
                sv.animate().translationX(container.getWidth()).setDuration(320).setInterpolator(Motion.EASE_IN_OUT)
                    .setUpdateListener(an -> Glass.Light.I.poke())
                    .withEndAction(() -> container.removeView(sv)).start();
            } else {
                container.removeView(sv);
            }
            h.fireDismiss();
            onChange.run();
        }

        /** Back pressed: pops the top page; false when there is none. */
        boolean back() {
            if (stack.isEmpty()) return false;
            stack.get(stack.size() - 1).dismiss();
            return true;
        }

        /** Leaving the tab: close everything at once. */
        void clear() {
            pendingPop = null;
            for (int i = stack.size() - 1; i >= 0; i--) finishPop(stack.get(i), false);
            if (base != null) { base.setTranslationX(0); base.setAlpha(1f); base.setVisibility(View.VISIBLE); }
        }
    }
}
