package personal.framecamera;

import android.content.Context;
import android.graphics.*;
import android.net.Uri;
import android.util.AtomicFile;
import java.io.*;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;

final class Frames {
    private static final ExecutorService worker = Executors.newSingleThreadExecutor();
    static volatile Bitmap source;
    static float zoom = 1, x, y;
    static int angle;                 // degrees, any value (free rotation)
    static boolean portrait;
    static boolean enabled = true;
    static boolean flip;              // mirror horizontally
    static int fit;                   // 0 auto, 1 fill, 2 fit
    static float bright, contrast = 1, sat = 1;  // image adjustments
    static boolean resumeClip;
    // Global settings (not per item).
    static boolean stamp;             // burn a timestamp + counter into the feed
    private static long frameCount;
    private static long generation;

    static void load(Context c) {
        android.content.SharedPreferences p=c.getSharedPreferences("frame",0);
        stamp=p.getBoolean("stamp",false);
        if (source != null) return;
        source = BitmapFactory.decodeFile(new File(c.getFilesDir(),"source.jpg").getPath());
        enabled=p.getBoolean("enabled",true);
        portrait=p.getBoolean("portrait",false);
        zoom=p.getFloat("zoom",1); x=p.getFloat("x",0); y=p.getFloat("y",0); angle=p.getInt("angle",0);
        flip=p.getBoolean("flip",false); fit=p.getInt("fit",0);
        bright=p.getFloat("bright",0); contrast=p.getFloat("contrast",1); sat=p.getFloat("sat",1);
        Clip.restore(c);
    }
    /** No media left: drop the source and show the emulator default image. */
    static void clear(Context c) {
        source=null; resumeClip=false;
        new File(c.getFilesDir(),"source.jpg").delete();
        boolean vertical=portrait;
        synchronized(Frames.class){generation++;}
        worker.execute(()->{
            try { writeRevision(c,vertical,false); }
            catch(IOException e){android.util.Log.e("FrameCamera","Cannot clear feed",e);}
        });
    }
    static void toggleFeed(Context c) {
        if(enabled) {
            resumeClip=Clip.playing;
            Clip.pause();
        }
        enabled=!enabled;
        publish(c);
        if(enabled && resumeClip && Clip.active())Clip.play();
        if(enabled)resumeClip=false;
    }
    static void reset(){ zoom=1; x=0; y=0; angle=0; flip=false; fit=0; }
    static void resetAdjust(){ bright=0; contrast=1; sat=1; }
    static boolean adjusted(){ return bright!=0 || contrast!=1 || sat!=1; }

    interface Writer { void run(FileOutputStream out) throws IOException; }
    static void write(Context c,String name,Writer writer) throws IOException {
        AtomicFile f=new AtomicFile(new File(c.getFilesDir(),name));
        FileOutputStream out=f.startWrite();
        try {writer.run(out); f.finishWrite(out);} catch(IOException | RuntimeException e){f.failWrite(out); throw e;}
    }
    static void publish(Context c) {
        c.getSharedPreferences("frame",0).edit().putFloat("zoom",zoom).putFloat("x",x)
            .putFloat("y",y).putInt("angle",angle).putBoolean("portrait",portrait).putBoolean("enabled",enabled)
            .putBoolean("flip",flip).putInt("fit",fit)
            .putFloat("bright",bright).putFloat("contrast",contrast).putFloat("sat",sat)
            .putBoolean("stamp",stamp).apply();
        render(c);
    }

    /** Colour filter for the current brightness/contrast/saturation, or null when all default. */
    static ColorMatrixColorFilter colorFilter() {
        if(!adjusted())return null;
        ColorMatrix cm=new ColorMatrix();
        cm.setSaturation(sat);
        float t=(1-contrast)*127.5f + bright*255f;
        ColorMatrix bc=new ColorMatrix(new float[]{
            contrast,0,0,0,t,
            0,contrast,0,0,t,
            0,0,contrast,0,t,
            0,0,0,1,0});
        bc.preConcat(cm);
        return new ColorMatrixColorFilter(bc);
    }

    static synchronized void render(Context c) {
        Bitmap src=source;
        if(src==null)return;
        long requested=++generation;
        float z=zoom, dx=x, dy=y;
        int a=angle, fitMode=fit;
        boolean vertical=portrait, active=enabled, mirror=flip, withStamp=stamp;
        ColorMatrixColorFilter filter=colorFilter();
        worker.execute(()->{
            synchronized(Frames.class){if(requested!=generation)return;}
            if(!active){
                try { writeRevision(c,vertical,false); }
                catch(IOException e){android.util.Log.e("FrameCamera","Cannot disable feed",e);}
                return;
            }
            int w=vertical?720:1280,h=960;
            Bitmap frame=Bitmap.createBitmap(1280,h,Bitmap.Config.ARGB_8888);
            Canvas cv=new Canvas(frame); cv.drawColor(Color.BLACK);
            boolean sideways=(a%180)!=0;
            int mediaWidth=sideways?src.getHeight():src.getWidth();
            int mediaHeight=sideways?src.getWidth():src.getHeight();
            float sx=(float)w/mediaWidth, sy=(float)h/mediaHeight;
            float fit;
            if(fitMode==1)fit=Math.max(sx,sy);
            else if(fitMode==2)fit=Math.min(sx,sy);
            else fit=vertical && mediaWidth>mediaHeight ? Math.max(sx,sy) : Math.min(sx,sy);
            Paint paint=new Paint(Paint.FILTER_BITMAP_FLAG);
            if(filter!=null)paint.setColorFilter(filter);
            cv.save();
            cv.translate(w*(0.5f+dx),h*(0.5f+dy)); cv.rotate(a); cv.scale((mirror?-1:1)*z*fit,z*fit);
            cv.drawBitmap(src,-src.getWidth()/2f,-src.getHeight()/2f,paint);
            cv.restore();
            if(withStamp)drawStamp(cv,w,h);
            try {
                write(c,"frame.jpg",out->{if(!frame.compress(Bitmap.CompressFormat.JPEG,90,out))throw new IOException();});
                writeRevision(c,vertical,true);
            } catch(IOException e){android.util.Log.e("FrameCamera","Cannot publish frame",e);}
            finally{frame.recycle();}
        });
    }

    /** Clock and incrementing counter, to check latency and that frames are fresh. */
    private static void drawStamp(Canvas cv,int w,int h){
        long n=++frameCount;
        java.text.SimpleDateFormat f=new java.text.SimpleDateFormat("HH:mm:ss.SSS",java.util.Locale.US);
        String text=f.format(new java.util.Date())+"  #"+n;
        Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setTextSize(34); p.setTypeface(Typeface.MONOSPACE);
        float tw=p.measureText(text);
        float pad=12, bx=16, by=h-16;
        Paint bg=new Paint(); bg.setColor(0xB0000000);
        cv.drawRect(bx-pad,by-44,bx+tw+pad,by+10,bg);
        p.setColor(0xFFFFFFFF);
        cv.drawText(text,bx,by,p);
    }

    private static void writeRevision(Context c,boolean vertical,boolean active) throws IOException {
        String state=(vertical?"P ":"L ")+(active?"on ":"off ")+System.nanoTime();
        write(c,"revision",out->out.write(state.getBytes("UTF-8")));
    }
}
