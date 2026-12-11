package personal.framecamera;

import android.graphics.*;

/** Generates built-in test images for camera testing. */
final class Patterns {
    static final String[] NAMES = {"Colour bars", "Checkerboard", "Focus chart", "Grid + centre", "Grey ramp"};
    private static final int W = 1280, H = 960;

    private Patterns() {}

    static Bitmap make(int type) {
        Bitmap b = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(b);
        cv.drawColor(Color.BLACK);
        switch (type) {
            case 0: bars(cv); break;
            case 1: checker(cv); break;
            case 2: focus(cv); break;
            case 3: grid(cv); break;
            default: ramp(cv); break;
        }
        return b;
    }

    private static void bars(Canvas cv) {
        int[] cols = {0xFFFFFFFF,0xFFFFFF00,0xFF00FFFF,0xFF00FF00,0xFFFF00FF,0xFFFF0000,0xFF0000FF,0xFF000000};
        Paint p = new Paint();
        float bw = (float) W / cols.length;
        for (int i = 0; i < cols.length; i++) { p.setColor(cols[i]); cv.drawRect(i*bw, 0, (i+1)*bw, H, p); }
    }

    private static void checker(Canvas cv) {
        Paint p = new Paint(); int s = 80;
        for (int y = 0; y < H; y += s) for (int x = 0; x < W; x += s) {
            p.setColor(((x/s + y/s) % 2 == 0) ? 0xFFFFFFFF : 0xFF202020);
            cv.drawRect(x, y, x+s, y+s, p);
        }
    }

    private static void focus(Canvas cv) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); p.setStyle(Paint.Style.STROKE);
        p.setColor(0xFFFFFFFF);
        float cx = W/2f, cy = H/2f;
        for (int r = 30; r < 520; r += 30) { p.setStrokeWidth(r/60f + 1); cv.drawCircle(cx, cy, r, p); }
        p.setStrokeWidth(2);
        for (int a = 0; a < 360; a += 15) {
            double rad = Math.toRadians(a);
            cv.drawLine(cx, cy, cx + (float)Math.cos(rad)*500, cy + (float)Math.sin(rad)*500, p);
        }
    }

    private static void grid(Canvas cv) {
        Paint p = new Paint(); p.setColor(0xFF2A2A2A); cv.drawRect(0,0,W,H,p);
        p.setColor(0xFF4C8DFF); p.setStrokeWidth(2);
        for (int x = 0; x <= W; x += 64) cv.drawLine(x,0,x,H,p);
        for (int y = 0; y <= H; y += 64) cv.drawLine(0,y,W,y,p);
        p.setColor(0xFFFF3B30); p.setStrokeWidth(4);
        cv.drawLine(W/2f,0,W/2f,H,p); cv.drawLine(0,H/2f,W,H/2f,p);
        p.setStyle(Paint.Style.STROKE); p.setColor(0xFF3DDC97); p.setStrokeWidth(4);
        cv.drawCircle(W/2f,H/2f,120,p);
    }

    private static void ramp(Canvas cv) {
        Paint p = new Paint();
        for (int x = 0; x < W; x++) { int v = x*255/(W-1); p.setColor(Color.rgb(v,v,v)); cv.drawRect(x,0,x+1,H,p); }
    }
}
