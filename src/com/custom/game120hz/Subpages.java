package com.custom.game120hz;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.TimeInterpolator;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.Dialog;
import android.graphics.Outline;
import android.graphics.Rect;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * In-tab subpages: detail screens slide in from the right inside the page area (the glass bar stays),
 * with a glass back button; back / back gesture / re-tapping the tab pops them with a spring.
 * A page opened by tapping a tile grows out of that tile instead, and shrinks back into it.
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
        private WeakReference<View> origin;   // the tile it grew out of
        private ValueAnimator zoom;
        private float grown = 1f, clipHeight, clipRadius;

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

        /** The page the user sees, not one with another page over it. */
        boolean isTop() {
            Host h = host(a);
            return h == null || !h.stack.isEmpty() && h.stack.get(h.stack.size() - 1) == this;
        }
        /** Runs whenever a page was opened or closed over this one. */
        Runnable onStack;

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
        java.util.function.IntConsumer onScroll = dy -> {};   // the bar compacts with subpages too

        Host(Activity a, FrameLayout container, Runnable onChange) {
            this.a = a;
            this.container = container;
            this.onChange = () -> {
                for (Handle h : stack) if (h.onStack != null) h.onStack.run();
                onChange.run();
            };
        }

        boolean isEmpty() { return stack.isEmpty(); }

        void setBase(View v) { base = v; }

        private int dp(float v) { return UiHelper.dp(a, v); }

        void push(Handle h) {
            View origin = Motion.takeOrigin();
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

            ScrollView sv = new PageScroll(a);
            sv.setFillViewport(true);
            sv.setVerticalScrollBarEnabled(false);
            sv.setClipToPadding(false);
            sv.setBackground(new Glass.Ambient());   // opaque: the page underneath doesn't show through
            sv.addView(col);
            UiHelper.applyNotchSafePadding(a, sv, 16, 8, 66 + 12 + 28);
            sv.setOnScrollChangeListener((v, x, y, ox, oy) -> { onScroll.accept(y - oy); Glass.Light.I.poke(); });
            h.page = sv;
            container.addView(sv, new FrameLayout.LayoutParams(-1, -1));

            View under = stack.isEmpty() ? base : stack.get(stack.size() - 1).page;
            stack.add(h);
            if (replace) {   // re-render of the same screen: swap without animation
                stack.remove(replaced);
                endZoom(replaced);
                container.removeView(replaced.page);
                replaced.gone = true;   // it's being rebuilt, not closed
                h.origin = replaced.origin;
            } else {
                Rect from = origin == null ? null : tileRect(origin, under);
                if (from != null) {
                    h.origin = new WeakReference<>(origin);
                    growFrom(h, under, from);
                } else {
                    slideIn(h, under);
                }
            }
            onChange.run();
        }

        private float width() {
            return container.getWidth() > 0 ? container.getWidth() : a.getResources().getDisplayMetrics().widthPixels;
        }

        private void slideIn(Handle h, View under) {
            float w = width();
            ScrollView sv = h.page;
            if (!ValueAnimator.areAnimatorsEnabled()) {
                if (under != null) hide(under, -w * 0.25f);
                return;
            }
            sv.setTranslationX(w);
            sv.animate().translationX(0).setDuration(460).setInterpolator(Motion.SPRING_SOFT)
                .setUpdateListener(an -> Glass.Light.I.poke()).start();
            if (under != null) {
                under.animate().translationX(-w * 0.25f).alpha(0.6f).setStartDelay(0).setDuration(420).setInterpolator(Motion.EASE_OUT)
                    .withEndAction(() -> { if (stack.contains(h)) under.setVisibility(View.INVISIBLE); }).start();
            }
        }

        private static void hide(View under, float shift) {
            under.animate().cancel();
            under.setTranslationX(shift);
            under.setAlpha(0.6f);
            under.setVisibility(View.INVISIBLE);
        }

        /** Where the tile is inside the page area; null if it isn't on the page being covered or is off screen. */
        private Rect tileRect(View tile, View under) {
            if (under == null || !tile.isAttachedToWindow() || tile.getWidth() == 0 || tile.getHeight() == 0
                || container.getWidth() == 0 || container.getHeight() == 0) return null;
            for (View v = tile; v != under; v = (View) v.getParent()) {
                if (v.getVisibility() != View.VISIBLE || !(v.getParent() instanceof View)) return null;
            }
            int[] at = new int[2], host = new int[2];
            tile.getLocationInWindow(at);
            container.getLocationInWindow(host);
            int x = at[0] - host[0], y = at[1] - host[1];
            Rect r = new Rect(x, y, x + tile.getWidth(), y + tile.getHeight());
            return r.centerX() >= 0 && r.centerX() < container.getWidth()
                && r.centerY() >= 0 && r.centerY() < container.getHeight() ? r : null;
        }

        private void growFrom(Handle h, View under, Rect from) {
            if (!ValueAnimator.areAnimatorsEnabled()) {
                hide(under, 0);
                return;
            }
            ScrollView sv = h.page;
            sv.setOutlineProvider(new ViewOutlineProvider() {
                @Override public void getOutline(View v, Outline o) {
                    o.setRoundRect(0, 0, container.getWidth(), Math.round(h.clipHeight), h.clipRadius);
                }
            });
            sv.setClipToOutline(true);
            sv.setPivotX(0);
            sv.setPivotY(0);
            zoom(h, from, 0f, 1f, 420, Motion.EASE_OUT, () -> endZoom(h));
            under.animate().alpha(0.6f).translationX(0).setStartDelay(0).setDuration(420).setInterpolator(Motion.EASE_OUT)
                .withEndAction(() -> { if (stack.contains(h)) under.setVisibility(View.INVISIBLE); }).start();
        }

        private void zoom(Handle h, Rect from, float start, float end, long ms, TimeInterpolator curve, Runnable done) {
            applyZoom(h, from, start);
            ValueAnimator z = ValueAnimator.ofFloat(start, end);
            z.setDuration(ms);
            z.setInterpolator(curve);
            z.addUpdateListener(an -> {
                applyZoom(h, from, (Float) an.getAnimatedValue());
                Glass.Light.I.poke();
            });
            z.addListener(new AnimatorListenerAdapter() {
                private boolean cancelled;
                @Override public void onAnimationCancel(Animator x) { cancelled = true; }
                @Override public void onAnimationEnd(Animator x) { if (!cancelled) done.run(); }
            });
            h.zoom = z;
            z.start();
        }

        /** p = 0: the page is the tile's size and place; p = 1: full screen. */
        private void applyZoom(Handle h, Rect from, float p) {
            float w = container.getWidth(), height = container.getHeight();
            float small = from.width() / w;
            float scale = small + (1f - small) * p;
            ScrollView sv = h.page;
            h.grown = p;
            h.clipHeight = (from.height() + (height - from.height()) * p) / scale;
            h.clipRadius = dp(22) * (1f - p) / scale;
            sv.setScaleX(scale);
            sv.setScaleY(scale);
            sv.setTranslationX(from.left * (1f - p));
            sv.setTranslationY(from.top * (1f - p));
            sv.setAlpha(Math.min(1f, p / 0.35f));
            sv.invalidateOutline();
        }

        /** Stops a grow/shrink and leaves the page at its normal, unclipped size. */
        private static void endZoom(Handle h) {
            if (h.zoom != null) h.zoom.cancel();
            h.zoom = null;
            h.grown = 1f;
            ScrollView sv = h.page;
            sv.setClipToOutline(false);
            sv.setScaleX(1f);
            sv.setScaleY(1f);
            sv.setTranslationX(0);
            sv.setTranslationY(0);
            sv.setAlpha(1f);
        }

        private void shrinkInto(Handle h, Rect to) {
            ScrollView sv = h.page;
            float start = h.grown;
            if (h.zoom != null) h.zoom.cancel();
            sv.animate().cancel();
            sv.setOutlineProvider(new ViewOutlineProvider() {
                @Override public void getOutline(View v, Outline o) {
                    o.setRoundRect(0, 0, container.getWidth(), Math.round(h.clipHeight), h.clipRadius);
                }
            });
            sv.setClipToOutline(true);
            sv.setPivotX(0);
            sv.setPivotY(0);
            zoom(h, to, start, 0f, 320, Motion.EASE_IN_OUT, () -> container.removeView(sv));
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
            animate &= ValueAnimator.areAnimatorsEnabled();
            View under = i == 0 ? base : stack.get(i - 1).page;
            boolean top = i == stack.size();
            if (top && under != null) {   // it was the top one: reveal what's under it
                under.setVisibility(View.VISIBLE);
                if (animate) {
                    under.animate().translationX(0).alpha(1f).setStartDelay(0).setDuration(380).setInterpolator(Motion.EASE_OUT).start();
                } else {
                    under.animate().cancel();
                    under.setTranslationX(0);
                    under.setAlpha(1f);
                }
            }
            ScrollView sv = h.page;
            View tile = h.origin == null ? null : h.origin.get();
            Rect to = animate && top && tile != null ? tileRect(tile, under) : null;
            if (to != null) {
                shrinkInto(h, to);
            } else if (animate) {
                if (h.zoom != null) endZoom(h);
                sv.animate().translationX(container.getWidth()).setDuration(320).setInterpolator(Motion.EASE_IN_OUT)
                    .setUpdateListener(an -> Glass.Light.I.poke())
                    .withEndAction(() -> container.removeView(sv)).start();
            } else {
                endZoom(h);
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

        /** The activity is going away: nothing to animate, but open pages still have things to stop. */
        void destroy() {
            pendingPop = null;
            for (int i = stack.size() - 1; i >= 0; i--) stack.get(i).fireDismiss();
            stack.clear();
        }

        /** Leaving the tab: close everything at once. */
        void clear() {
            pendingPop = null;
            for (int i = stack.size() - 1; i >= 0; i--) finishPop(stack.get(i), false);
            if (base != null) { base.animate().cancel(); base.setTranslationX(0); base.setAlpha(1f); base.setVisibility(View.VISIBLE); }
        }
    }
}
