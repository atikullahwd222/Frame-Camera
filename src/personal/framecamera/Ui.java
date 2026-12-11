package personal.framecamera;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.widget.TextView;

/** Shared palette and small view factories for the minimal dark look. */
final class Ui {
    static final int BG = 0xFF0B0C0E;
    static final int SURFACE = 0xFF16181C;
    static final int SURFACE_2 = 0xFF23262B;
    static final int PANEL = 0xF2131518;
    static final int LINE = 0x1FFFFFFF;
    static final int TEXT = 0xFFF4F5F7;
    static final int MUTED = 0xFF8E939B;
    static final int ON_LIGHT = 0xFF0B0C0E;
    static final int LIVE = 0xFF3DDC97;
    static final int IDLE = 0xFF5C6168;
    static final int RIPPLE = 0x33FFFFFF;

    static final Typeface MEDIUM = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    static final Typeface REGULAR = Typeface.create("sans-serif", Typeface.NORMAL);

    private Ui() {}

    static int dp(Context c, float n) { return Math.round(c.getResources().getDisplayMetrics().density * n); }

    static GradientDrawable shape(Context c, int color, float radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(c, radiusDp));
        return d;
    }

    static GradientDrawable outline(Context c, int fill, int stroke, float radiusDp) {
        GradientDrawable d = shape(c, fill, radiusDp);
        d.setStroke(Math.max(1, dp(c, 1)), stroke);
        return d;
    }

    static GradientDrawable circle(int color) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(color);
        return d;
    }

    /** Wraps a background in a touch ripple clipped to its shape. */
    static Drawable press(Drawable background, int ripple) {
        return new RippleDrawable(ColorStateList.valueOf(ripple), background, background);
    }

    static TextView text(Context c, String s, float sp, int color, Typeface face) {
        TextView v = new TextView(c);
        v.setText(s);
        v.setTextSize(sp);
        v.setTextColor(color);
        v.setTypeface(face);
        v.setIncludeFontPadding(false);
        return v;
    }

    /** A centred, pressable label. Text-style glyphs get U+FE0E so they never render as emoji. */
    static TextView tap(Context c, String s, float sp, int color, Drawable bg, int ripple) {
        TextView v = text(c, s, sp, color, MEDIUM);
        v.setGravity(Gravity.CENTER);
        v.setSingleLine(true);
        v.setBackground(press(bg, ripple));
        v.setClickable(true);
        return v;
    }

    static String glyph(String s) { return s + "︎"; }
}
