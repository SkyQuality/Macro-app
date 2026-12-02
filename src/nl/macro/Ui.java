package nl.macro;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Kleine helpers voor een consistente, rustige UI zonder XML-layouts. */
public final class Ui {
    public static int BG, CARD, TEXT, SUB, BORDER, ACCENT, ACCENT_SOFT, DANGER, OK, MUTED_BG;

    public static boolean night(Context c) {
        return (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
    }

    public static void init(Context c) {
        boolean n = night(c);
        BG = n ? 0xFF0F1115 : 0xFFF5F6F8;
        CARD = n ? 0xFF1A1D23 : 0xFFFFFFFF;
        TEXT = n ? 0xFFF1F2F4 : 0xFF111318;
        SUB = n ? 0xFFA3A9B5 : 0xFF4B5160;
        BORDER = n ? 0xFF2A2E36 : 0xFFE6E8EC;
        ACCENT = n ? 0xFF3B82F6 : 0xFF2563EB;
        ACCENT_SOFT = n ? 0xFF1E2A44 : 0xFFEAF0FE;
        DANGER = n ? 0xFFF87171 : 0xFFB42318;
        OK = n ? 0xFF4ADE80 : 0xFF16A34A;
        MUTED_BG = n ? 0xFF242830 : 0xFFF0F1F4;
    }

    public static int dp(Context c, float v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, c.getResources().getDisplayMetrics());
    }

    public static GradientDrawable round(Context c, int color, float radiusDp, int strokeColor) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(c, radiusDp));
        if (strokeColor != 0) g.setStroke(dp(c, 1), strokeColor);
        return g;
    }

    public static void clickable(Context c, View v, GradientDrawable bg) {
        v.setBackground(new RippleDrawable(ColorStateList.valueOf(0x22888888), bg, bg));
        v.setClickable(true);
        v.setFocusable(true);
    }

    public static TextView text(Context c, String s, float sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return t;
    }

    public static TextView label(Context c, String s) {
        TextView t = text(c, s.toUpperCase(), 12, ACCENT, true);
        t.setLetterSpacing(0.06f);
        t.setPadding(dp(c, 4), dp(c, 18), dp(c, 4), dp(c, 8));
        return t;
    }

    public static TextView greyLabel(Context c, String s) {
        TextView t = text(c, s.toUpperCase(), 12, SUB, true);
        t.setLetterSpacing(0.06f);
        t.setPadding(dp(c, 4), dp(c, 18), dp(c, 4), dp(c, 8));
        return t;
    }

    public static LinearLayout card(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setBackground(round(c, CARD, 16, BORDER));
        int p = dp(c, 16);
        l.setPadding(p, p, p, p);
        return l;
    }

    public static TextView button(Context c, String s, boolean primary, View.OnClickListener l) {
        TextView b = text(c, s, 15, primary ? 0xFFFFFFFF : TEXT, true);
        b.setGravity(Gravity.CENTER);
        b.setMinHeight(dp(c, 48));
        b.setPadding(dp(c, 16), 0, dp(c, 16), 0);
        clickable(c, b, primary ? round(c, ACCENT, 14, 0) : round(c, CARD, 14, BORDER));
        b.setOnClickListener(l);
        return b;
    }

    public static TextView linkButton(Context c, String s, View.OnClickListener l) {
        TextView b = text(c, s, 14, ACCENT, true);
        b.setPadding(dp(c, 4), dp(c, 10), dp(c, 4), dp(c, 10));
        b.setMinHeight(dp(c, 44));
        b.setGravity(Gravity.CENTER_VERTICAL);
        b.setOnClickListener(l);
        b.setClickable(true);
        return b;
    }

    public static LinearLayout.LayoutParams lp(int w, int h) {
        return new LinearLayout.LayoutParams(w, h);
    }

    public static LinearLayout.LayoutParams lpm(Context c, int w, int h, int topDp) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.topMargin = dp(c, topDp);
        return p;
    }

    public static LinearLayout.LayoutParams weight(float w) {
        return new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, w);
    }

    public static LinearLayout row(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    public static LinearLayout col(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    public static AlertDialog.Builder dialog(Context c) {
        return new AlertDialog.Builder(c);
    }

    public static void applyWindow(Activity a) {
        a.getWindow().getDecorView().setBackgroundColor(BG);
    }
}
