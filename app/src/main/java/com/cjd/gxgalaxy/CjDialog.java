package com.cjd.gxgalaxy;

import android.app.Activity;
import android.app.Dialog;
import android.content.DialogInterface;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.BaseAdapter;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.HashMap;
import java.util.Map;

/**
 * Gx Galaxy's modern dialog (v0.21): a custom Dialog with a
 * 24dp rounded card, stacked full-width pill buttons and a
 * dimmed background — no stock AlertDialog window or buttons
 * anywhere. Colors resolve from the app theme attrs, so the
 * dark cockpit theme and the Light theme both work, and the
 * primary pill wears Gx's violet-to-cyan gradient.
 *
 * The body — message text, a custom view, or a tappable
 * list — sits in a scroll area capped at 55% of the screen
 * height (the v0.19 dialogScroll behavior, merged in), so a
 * long Help or What's-new body can never push the title or
 * the buttons off-screen: title on top, buttons pinned at
 * the bottom, body scrolling between them. Back and a tap
 * outside always dismiss (unless setCancelable(false)), and
 * dismissing only closes the card — it never cancels work
 * already running (a boost, a session, a download).
 *
 * Builder is a drop-in for the AlertDialog.Builder calls
 * this app used: setTitle / setMessage / setView /
 * setItems / setSingleChoiceItems / setMultiChoiceItems /
 * setPositiveButton / setNegativeButton / setNeutralButton /
 * setCancelable / create / show, with the same listener
 * signatures. Positive is the primary pill (or the
 * destructive pill when its label says Delete / Clear /
 * Replace), Neutral and Negative are soft pills below it.
 * setPositiveButtonKeepOpen keeps the card up after the tap
 * (the update download), and setPinnedFooter pins a view
 * (download progress) between the scrolling body and the
 * buttons. The Wake-style show(...) helper is here too for
 * one-off cards.
 */
public final class CjDialog {

    public enum Style { PRIMARY, SOFT, DESTRUCTIVE }

    /** One pill button for the direct show(...) helper. */
    public static final class Button {
        public final String text;
        public final Style style;
        public final Runnable onClick;
        /** True (default): tapping dismisses the dialog. */
        public boolean dismiss = true;

        public Button(String text, Style style, Runnable onClick) {
            this.text = text;
            this.style = style;
            this.onClick = onClick;
        }

        public Button keepOpen() { dismiss = false; return this; }
    }

    /** The built dialog; remembers its pill views so a
     *  keep-open action can disable its own button. */
    public static final class CardDialog extends Dialog {
        final Map<Integer, View> buttonViews = new HashMap<>();

        CardDialog(Activity activity) {
            super(activity);
        }
    }

    private CjDialog() {}

    // -----------------------------------------------------
    // Direct helper (WakeDialog shape)

    public static Dialog show(Activity activity, String title,
                              View content, Button... buttons) {
        Builder b = new Builder(activity);
        b.setTitle(title);
        if (content != null) b.setView(content);
        for (Button btn : buttons) {
            b.addButton(btn.text, btn.style, btn.dismiss,
                    btn.onClick == null ? null
                            : (d, w) -> btn.onClick.run());
        }
        return b.show();
    }

    /** Enable/disable one pill (DialogInterface.BUTTON_*)
     *  on a shown card; a disabled pill also dims. */
    public static void setButtonEnabled(DialogInterface dialog,
                                        int which, boolean enabled) {
        if (dialog instanceof CardDialog) {
            View v = ((CardDialog) dialog).buttonViews.get(which);
            if (v != null) {
                v.setEnabled(enabled);
                v.setAlpha(enabled ? 1f : 0.5f);
            }
        }
    }

    // -----------------------------------------------------
    // Builder (AlertDialog.Builder-compatible surface)

    public static final class Builder {
        private final Activity activity;
        private CharSequence title;
        private CharSequence message;
        private View customView;
        private View pinnedFooter;
        private CharSequence[] items;
        private DialogInterface.OnClickListener itemsListener;
        private CharSequence[] singleItems;
        private int singleChecked = -1;
        private DialogInterface.OnClickListener singleListener;
        private CharSequence[] multiItems;
        private boolean[] multiChecked;
        private DialogInterface.OnMultiChoiceClickListener multiListener;
        private boolean cancelable = true;
        private DialogInterface.OnDismissListener dismissListener;
        private DialogInterface.OnCancelListener cancelListener;
        private DialogInterface.OnShowListener showListener;

        private static final class Spec {
            final int which;
            final String text;
            Style style;
            final boolean dismiss;
            final DialogInterface.OnClickListener listener;

            Spec(int which, String text, Style style,
                 boolean dismiss,
                 DialogInterface.OnClickListener listener) {
                this.which = which;
                this.text = text;
                this.style = style;
                this.dismiss = dismiss;
                this.listener = listener;
            }
        }

        private Spec positive;
        private Spec neutral;
        private Spec negative;
        private final java.util.List<Spec> extra =
                new java.util.ArrayList<>();
        private int extraWhich = 100;

        public Builder(Activity activity) {
            this.activity = activity;
        }

        public Builder setTitle(CharSequence title) {
            this.title = title;
            return this;
        }

        public Builder setTitle(int resId) {
            this.title = activity.getText(resId);
            return this;
        }

        public Builder setMessage(CharSequence message) {
            this.message = message;
            return this;
        }

        public Builder setMessage(int resId) {
            this.message = activity.getText(resId);
            return this;
        }

        public Builder setView(View view) {
            this.customView = view;
            return this;
        }

        /** A view pinned between the scrolling body and the
         *  buttons — always visible (update progress). */
        public Builder setPinnedFooter(View view) {
            this.pinnedFooter = view;
            return this;
        }

        public Builder setPositiveButton(
                CharSequence text,
                DialogInterface.OnClickListener listener) {
            positive = new Spec(DialogInterface.BUTTON_POSITIVE,
                    text == null ? "" : text.toString(),
                    isDestructive(text) ? Style.DESTRUCTIVE
                            : Style.PRIMARY, true, listener);
            return this;
        }

        /** Positive pill that keeps the card open after the
         *  tap (the update download runs behind it). */
        public Builder setPositiveButtonKeepOpen(
                CharSequence text,
                DialogInterface.OnClickListener listener) {
            positive = new Spec(DialogInterface.BUTTON_POSITIVE,
                    text == null ? "" : text.toString(),
                    isDestructive(text) ? Style.DESTRUCTIVE
                            : Style.PRIMARY, false, listener);
            return this;
        }

        /** Force the positive pill destructive (red text)
         *  or primary, overriding the label guess. */
        public Builder setPositiveDestructive(boolean destructive) {
            if (positive != null) {
                positive.style = destructive
                        ? Style.DESTRUCTIVE : Style.PRIMARY;
            }
            return this;
        }

        public Builder setNegativeButton(
                CharSequence text,
                DialogInterface.OnClickListener listener) {
            negative = new Spec(DialogInterface.BUTTON_NEGATIVE,
                    text == null ? "" : text.toString(),
                    Style.SOFT, true, listener);
            return this;
        }

        public Builder setNeutralButton(
                CharSequence text,
                DialogInterface.OnClickListener listener) {
            neutral = new Spec(DialogInterface.BUTTON_NEUTRAL,
                    text == null ? "" : text.toString(),
                    Style.SOFT, true, listener);
            return this;
        }

        /** Extra pill for the direct show(...) helper. */
        Builder addButton(String text, Style style,
                          boolean dismiss,
                          DialogInterface.OnClickListener listener) {
            extra.add(new Spec(extraWhich++, text, style,
                    dismiss, listener));
            return this;
        }

        public Builder setItems(
                CharSequence[] items,
                DialogInterface.OnClickListener listener) {
            this.items = items;
            this.itemsListener = listener;
            return this;
        }

        public Builder setSingleChoiceItems(
                CharSequence[] items, int checkedItem,
                DialogInterface.OnClickListener listener) {
            this.singleItems = items;
            this.singleChecked = checkedItem;
            this.singleListener = listener;
            return this;
        }

        public Builder setMultiChoiceItems(
                CharSequence[] items, boolean[] checkedItems,
                DialogInterface.OnMultiChoiceClickListener listener) {
            this.multiItems = items;
            this.multiChecked = checkedItems;
            this.multiListener = listener;
            return this;
        }

        public Builder setCancelable(boolean cancelable) {
            this.cancelable = cancelable;
            return this;
        }

        public Builder setOnDismissListener(
                DialogInterface.OnDismissListener listener) {
            this.dismissListener = listener;
            return this;
        }

        public Builder setOnCancelListener(
                DialogInterface.OnCancelListener listener) {
            this.cancelListener = listener;
            return this;
        }

        public Builder setOnShowListener(
                DialogInterface.OnShowListener listener) {
            this.showListener = listener;
            return this;
        }

        public Dialog create() {
            return build();
        }

        public Dialog show() {
            Dialog d = build();
            if (!activity.isFinishing()
                    && !activity.isDestroyed()) {
                d.show();
            }
            return d;
        }

        private static boolean isDestructive(CharSequence text) {
            if (text == null) return false;
            String t = text.toString().toLowerCase(
                    java.util.Locale.US);
            return t.contains("delete") || t.contains("clear")
                    || t.contains("replace");
        }

        private java.util.List<Spec> specsInOrder() {
            java.util.List<Spec> out = new java.util.ArrayList<>();
            if (positive != null) out.add(positive);
            out.addAll(extra);
            if (neutral != null) out.add(neutral);
            if (negative != null) out.add(negative);
            return out;
        }

        private Dialog build() {
            final Activity a = activity;
            int ink = attr(a, R.attr.appInk, Color.BLACK);
            int inkSoft = attr(a, R.attr.appInkSoft, ink);
            int accentInk = attr(a, R.attr.appAccentInk,
                    Color.WHITE);
            int error = attr(a, R.attr.appError, 0xFFE5484D);
            int line = attr(a, R.attr.appLine, 0x33000000);

            LinearLayout root = new LinearLayout(a);
            root.setOrientation(LinearLayout.VERTICAL);
            root.setBackgroundResource(R.drawable.card_bg);
            root.setPadding(dp(a, 22), dp(a, 20),
                    dp(a, 22), dp(a, 16));

            if (title != null && title.length() > 0) {
                TextView t = new TextView(a);
                t.setText(title);
                t.setTextSize(19);
                t.setTypeface(Typeface.DEFAULT_BOLD);
                t.setTextColor(ink);
                root.addView(t, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT));
            }

            java.util.List<Spec> specs = specsInOrder();
            int screenH = a.getResources().getDisplayMetrics()
                    .heightPixels;
            int capPx = (int) (screenH * 0.55f);
            // Keep the whole card on short (landscape)
            // screens: shrink the body cap before the title
            // or buttons could be pushed off.
            int chrome = dp(a, 120) + specs.size() * dp(a, 56)
                    + (pinnedFooter != null ? dp(a, 48) : 0);
            capPx = Math.max(dp(a, 80),
                    Math.min(capPx, (int) (screenH * 0.92f)
                            - chrome));

            CardDialog dialog = new CardDialog(a);

            View body = buildBody(a, dialog, ink, inkSoft,
                    accentInk, line, capPx);
            if (body != null) {
                LinearLayout.LayoutParams blp =
                        new LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.WRAP_CONTENT);
                blp.topMargin = dp(a, 10);
                root.addView(body, blp);
            }

            if (pinnedFooter != null) {
                if (pinnedFooter.getParent() != null) {
                    ((ViewGroup) pinnedFooter.getParent())
                            .removeView(pinnedFooter);
                }
                LinearLayout.LayoutParams flp =
                        new LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.WRAP_CONTENT);
                flp.topMargin = dp(a, 6);
                root.addView(pinnedFooter, flp);
            }

            for (Spec s : specs) {
                TextView btn = pill(a, s.text, s.style,
                        ink, accentInk, error);
                LinearLayout.LayoutParams plp =
                        new LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.WRAP_CONTENT);
                plp.topMargin = dp(a, 10);
                root.addView(btn, plp);
                dialog.buttonViews.put(s.which, btn);
                btn.setOnClickListener(v -> {
                    GxHaptics.tap(v);
                    if (s.dismiss) dialog.dismiss();
                    if (s.listener != null) {
                        s.listener.onClick(dialog, s.which);
                    }
                });
            }

            dialog.setContentView(root);
            dialog.setCancelable(cancelable);
            dialog.setCanceledOnTouchOutside(cancelable);
            if (dismissListener != null) {
                dialog.setOnDismissListener(dismissListener);
            }
            if (cancelListener != null) {
                dialog.setOnCancelListener(cancelListener);
            }
            if (showListener != null) {
                dialog.setOnShowListener(showListener);
            }
            Window w = dialog.getWindow();
            if (w != null) {
                w.setBackgroundDrawable(
                        new ColorDrawable(Color.TRANSPARENT));
                w.setDimAmount(0.5f);
                w.addFlags(WindowManager.LayoutParams
                        .FLAG_DIM_BEHIND);
                int screenW = a.getResources()
                        .getDisplayMetrics().widthPixels;
                int width = Math.min(dp(a, 420),
                        (int) (screenW * 0.9f));
                w.setLayout(width,
                        WindowManager.LayoutParams.WRAP_CONTENT);
                w.setGravity(Gravity.CENTER);
                w.setWindowAnimations(
                        android.R.style.Animation_Dialog);
                w.setSoftInputMode(WindowManager.LayoutParams
                        .SOFT_INPUT_ADJUST_RESIZE);
            }
            return dialog;
        }

        private View buildBody(Activity a, CardDialog dialog,
                               int ink, int inkSoft,
                               int accentInk, int line,
                               int capPx) {
            boolean hasList = items != null
                    || singleItems != null || multiItems != null;
            if (customView != null) {
                if (customView.getParent() != null) {
                    ((ViewGroup) customView.getParent())
                            .removeView(customView);
                }
                return cappedScroll(a, customView, capPx);
            }
            if (!hasList && message == null) return null;
            if (!hasList) {
                TextView tv = new TextView(a);
                tv.setText(message);
                tv.setTextSize(15);
                tv.setTextColor(inkSoft);
                tv.setLineSpacing(0, 1.15f);
                return cappedScroll(a, tv, capPx);
            }
            LinearLayout col = new LinearLayout(a);
            col.setOrientation(LinearLayout.VERTICAL);
            if (message != null) {
                TextView tv = new TextView(a);
                tv.setText(message);
                tv.setTextSize(15);
                tv.setTextColor(inkSoft);
                tv.setLineSpacing(0, 1.15f);
                LinearLayout.LayoutParams mlp =
                        new LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.WRAP_CONTENT);
                mlp.bottomMargin = dp(a, 6);
                col.addView(tv, mlp);
            }
            ListView list = new ListView(a);
            list.setDivider(new ColorDrawable(line));
            list.setDividerHeight(Math.max(1, dp(a, 1)));
            list.setSelector(new ColorDrawable(
                    Color.TRANSPARENT));
            list.setCacheColorHint(Color.TRANSPARENT);
            list.setVerticalScrollBarEnabled(true);
            final CharSequence[] rows = items != null ? items
                    : singleItems != null ? singleItems
                    : multiItems;
            int count = rows == null ? 0 : rows.length;
            int listH = Math.min(capPx,
                    count * dp(a, 52) + Math.max(0, count - 1));
            list.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    Math.max(dp(a, 52), listH)));
            list.setAdapter(new BaseAdapter() {
                @Override
                public int getCount() {
                    return rows == null ? 0 : rows.length;
                }

                @Override
                public Object getItem(int i) {
                    return rows[i];
                }

                @Override
                public long getItemId(int i) {
                    return i;
                }

                @Override
                public View getView(int i, View convert,
                                    ViewGroup parent) {
                    return rowView(a, i, rows[i], ink,
                            accentInk);
                }
            });
            list.setOnItemClickListener((parent, view, pos, id) -> {
                GxHaptics.tap(view);
                if (items != null) {
                    dialog.dismiss();
                    if (itemsListener != null) {
                        itemsListener.onClick(dialog, pos);
                    }
                } else if (singleItems != null) {
                    singleChecked = pos;
                    ((BaseAdapter) list.getAdapter())
                            .notifyDataSetChanged();
                    if (singleListener != null) {
                        singleListener.onClick(dialog, pos);
                    }
                } else if (multiItems != null
                        && multiChecked != null
                        && pos < multiChecked.length) {
                    multiChecked[pos] = !multiChecked[pos];
                    ((BaseAdapter) list.getAdapter())
                            .notifyDataSetChanged();
                    if (multiListener != null) {
                        multiListener.onClick(dialog, pos,
                                multiChecked[pos]);
                    }
                }
            });
            col.addView(list);
            return col;
        }

        private View rowView(Activity a, int pos,
                             CharSequence label, int ink,
                             int accentInk) {
            LinearLayout row = new LinearLayout(a);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(a, 4), dp(a, 13),
                    dp(a, 4), dp(a, 13));
            row.setMinimumHeight(dp(a, 52));
            TextView tv = new TextView(a);
            tv.setText(label);
            tv.setTextSize(16);
            tv.setTextColor(ink);
            row.addView(tv, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            if (multiItems != null) {
                boolean on = multiChecked != null
                        && pos < multiChecked.length
                        && multiChecked[pos];
                TextView box = new TextView(a);
                box.setText(on ? "✓" : "");
                box.setTextSize(14);
                box.setTypeface(Typeface.DEFAULT_BOLD);
                box.setGravity(Gravity.CENTER);
                box.setTextColor(accentInk);
                GradientDrawable bg = new GradientDrawable();
                bg.setCornerRadius(dp(a, 7));
                if (on) {
                    bg.setColor(attr(a, R.attr.appAccent,
                            0xFF8B5CFF));
                } else {
                    bg.setColor(Color.TRANSPARENT);
                    bg.setStroke(Math.max(1, dp(a, 1)),
                            attr(a, R.attr.appLine, 0x33000000));
                }
                box.setBackground(bg);
                LinearLayout.LayoutParams blp =
                        new LinearLayout.LayoutParams(
                                dp(a, 24), dp(a, 24));
                blp.leftMargin = dp(a, 10);
                row.addView(box, blp);
            } else if (singleItems != null) {
                boolean on = pos == singleChecked;
                TextView dot = new TextView(a);
                dot.setText(on ? "●" : "○");
                dot.setTextSize(15);
                dot.setGravity(Gravity.CENTER);
                dot.setTextColor(on
                        ? attr(a, R.attr.appAccent, 0xFF8B5CFF)
                        : attr(a, R.attr.appInkSoft, ink));
                LinearLayout.LayoutParams dlp =
                        new LinearLayout.LayoutParams(
                                dp(a, 24), dp(a, 24));
                dlp.leftMargin = dp(a, 10);
                row.addView(dot, dlp);
            }
            return row;
        }
    }

    // -----------------------------------------------------
    // Shared pieces

    private static TextView pill(Activity a, String text,
                                 Style style, int ink,
                                 int accentInk, int error) {
        TextView btn = new TextView(a);
        btn.setText(text);
        btn.setTextSize(16);
        btn.setTypeface(Typeface.DEFAULT_BOLD);
        btn.setGravity(Gravity.CENTER);
        btn.setPadding(dp(a, 14), dp(a, 13),
                dp(a, 14), dp(a, 13));
        btn.setClickable(true);
        btn.setFocusable(true);
        switch (style) {
            case PRIMARY:
                btn.setBackgroundResource(R.drawable.btn_primary);
                btn.setTextColor(accentInk);
                break;
            case DESTRUCTIVE:
                btn.setBackgroundResource(R.drawable.btn_soft);
                btn.setTextColor(error);
                break;
            default:
                btn.setBackgroundResource(R.drawable.btn_soft);
                btn.setTextColor(ink);
                break;
        }
        return btn;
    }

    /** The capped body scroll (v0.19 dialogScroll, merged):
     *  content taller than the cap scrolls; title, pinned
     *  footer and buttons stay outside it. */
    private static ScrollView cappedScroll(Activity a,
                                           View content,
                                           final int capPx) {
        ScrollView scroll = new ScrollView(a) {
            @Override
            protected void onMeasure(int widthSpec,
                                     int heightSpec) {
                int maxH = capPx;
                int mode = MeasureSpec.getMode(heightSpec);
                if (mode != MeasureSpec.UNSPECIFIED) {
                    maxH = Math.min(maxH,
                            MeasureSpec.getSize(heightSpec));
                }
                super.onMeasure(widthSpec, MeasureSpec
                        .makeMeasureSpec(maxH,
                                MeasureSpec.AT_MOST));
            }
        };
        scroll.setFillViewport(false);
        scroll.setVerticalScrollBarEnabled(true);
        scroll.addView(content, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        return scroll;
    }

    private static int attr(Activity a, int attrId, int fallback) {
        TypedValue tv = new TypedValue();
        return a.getTheme().resolveAttribute(attrId, tv, true)
                ? tv.data : fallback;
    }

    private static int dp(Activity a, int v) {
        return Math.round(v * a.getResources()
                .getDisplayMetrics().density);
    }
}
