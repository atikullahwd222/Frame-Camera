package personal.framecamera;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

/** Square library thumbnail: centre-cropped preview, video badge, white ring when live. */
final class Tiles {
    private Tiles() {}

    static View tile(Context c, Library.Item it, boolean selected, int size, float radiusDp) {
        FrameLayout tile = new FrameLayout(c);
        tile.setBackground(Ui.shape(c, Ui.SURFACE_2, radiusDp));
        tile.setClipToOutline(true);
        tile.setClickable(true);
        tile.setContentDescription((it.video ? "Video" : "Photo") + (selected ? ", live" : ""));

        ImageView img = new ImageView(c);
        img.setScaleType(ImageView.ScaleType.CENTER_CROP);
        Bitmap b = Library.thumb(c, it);
        if (b != null) img.setImageBitmap(b);
        img.setAlpha(selected ? 1f : 0.62f);
        tile.addView(img, new FrameLayout.LayoutParams(-1, -1));

        if (it.video) {
            TextView badge = Ui.text(c, Ui.glyph("▶"), size > Ui.dp(c, 56) ? 10 : 8, Ui.TEXT, Ui.MEDIUM);
            badge.setGravity(Gravity.CENTER);
            badge.setBackground(Ui.circle(0x99000000));
            int s = Math.round(size * 0.32f);
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(s, s, Gravity.BOTTOM | Gravity.START);
            int m = Math.round(size * 0.08f);
            lp.setMargins(m, 0, 0, m);
            tile.addView(badge, lp);
        }

        GradientDrawable ring = new GradientDrawable();
        ring.setCornerRadius(Ui.dp(c, radiusDp));
        if (selected) ring.setStroke(Ui.dp(c, 2), Ui.TEXT);
        else ring.setStroke(Math.max(1, Ui.dp(c, 1)), Ui.LINE);
        tile.setForeground(new android.graphics.drawable.RippleDrawable(
            android.content.res.ColorStateList.valueOf(Ui.RIPPLE), ring, Ui.shape(c, 0xFFFFFFFF, radiusDp)));
        return tile;
    }
}
