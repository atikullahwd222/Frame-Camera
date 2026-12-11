package personal.framecamera;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.CameraManager;
import android.media.ImageFormat;
import android.media.ImageReader;
import android.os.Handler;
import android.os.HandlerThread;
import android.view.Surface;

import java.util.ArrayList;
import java.util.List;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/**
 * Stage 1: take the preview surface away from the camera and paint a test
 * pattern on it, so we can prove the hook is live inside a third-party app.
 */
public class FrameHook implements IXposedHookLoadPackage {

    static final String SELF = "personal.framecamera";

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lp) {
        if (SELF.equals(lp.packageName)) return;
        try {
            XposedHelpers.findAndHookMethod(CameraManager.class, "openCamera",
                    String.class, CameraDevice.StateCallback.class, Handler.class,
                    new XC_MethodHook() {
                        @Override protected void beforeHookedMethod(MethodHookParam p) {
                            CameraDevice.StateCallback inner = (CameraDevice.StateCallback) p.args[1];
                            if (inner != null) p.args[1] = new Wrap(inner);
                        }
                    });
            XposedBridge.log("FrameHook armed in " + lp.packageName);
        } catch (Throwable t) {
            XposedBridge.log("FrameHook openCamera: " + t);
        }
    }

    static final class Wrap extends CameraDevice.StateCallback {
        final CameraDevice.StateCallback inner;
        Wrap(CameraDevice.StateCallback inner) { this.inner = inner; }
        @Override public void onOpened(CameraDevice d) { hook(d); inner.onOpened(d); }
        @Override public void onDisconnected(CameraDevice d) { inner.onDisconnected(d); }
        @Override public void onError(CameraDevice d, int e) { inner.onError(d, e); }
    }

    static void hook(CameraDevice device) {
        try {
            XposedHelpers.findAndHookMethod(device.getClass(), "createCaptureSession",
                    List.class, CameraDevice.StateCallback.class, Handler.class,
                    new XC_MethodHook() {
                        @SuppressWarnings("unchecked")
                        @Override protected void beforeHookedMethod(MethodHookParam p) {
                            List<Surface> given = (List<Surface>) p.args[0];
                            if (given == null || given.isEmpty()) return;
                            List<Surface> keep = new ArrayList<>(given);
                            Surface preview = keep.remove(0);
                            Painter.start(preview);
                            keep.add(dummy());   // camera needs at least one output
                            p.args[0] = keep;
                        }
                    });
        } catch (Throwable t) {
            XposedBridge.log("FrameHook device: " + t);
        }
    }

    static ImageReader reader;

    static Surface dummy() {
        if (reader == null) reader = ImageReader.newInstance(1280, 960, ImageFormat.YUV_420_888, 2);
        return reader.getSurface();
    }

    /** Paints a test pattern onto a surface we took from the camera. */
    static final class Painter implements Runnable {
        static HandlerThread thread;
        static Handler handler;
        static Surface surface;
        static volatile boolean running;
        static long frames;

        static void start(Surface s) {
            surface = s;
            running = true;
            if (thread == null) {
                thread = new HandlerThread("frame-painter");
                thread.start();
                handler = new Handler(thread.getLooper());
            }
            handler.removeCallbacksAndMessages(null);
            handler.post(new Painter());
        }

        @Override public void run() {
            Surface s = surface;
            if (!running || s == null) return;
            Canvas cv = null;
            try {
                cv = s.lockCanvas(null);
                if (cv != null) draw(cv);
            } catch (Throwable ignored) {
            } finally {
                if (cv != null) {
                    try { s.unlockCanvasAndPost(cv); } catch (Throwable ignored) {}
                }
            }
            if (running && handler != null) handler.postDelayed(this, 66);
        }

        static void draw(Canvas cv) {
            int w = cv.getWidth(), h = cv.getHeight();
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setColor(0xFF101014);
            cv.drawRect(0, 0, w, h, p);
            p.setColor(0xFF3DDC97);
            int cell = Math.max(24, w / 16);
            for (int y = 0; y < h; y += cell)
                for (int x = 0; x < w; x += cell)
                    if (((x / cell) + (y / cell)) % 2 == 0) cv.drawRect(x, y, x + cell, y + cell, p);
            p.setColor(Color.WHITE);
            p.setTextSize(Math.max(28, w / 24f));
            p.setTypeface(Typeface.MONOSPACE);
            cv.drawText("FRAME HOOK  " + w + "x" + h + "  #" + (++frames), 24, h - 32f, p);
        }
    }
}