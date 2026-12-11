package personal.framecamera;

import android.content.Context;
import android.graphics.Bitmap;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.widget.Toast;
import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Plays the selected video by sampling frames on a delta clock. Supports speed, an A-B segment loop and frame stepping. */
final class Clip {
    private static final Handler main = new Handler(Looper.getMainLooper());
    private static final ExecutorService decoder = Executors.newSingleThreadExecutor();
    private static final long FRAME_MS = 1000/30;
    private static MediaMetadataRetriever reader;
    static boolean playing, loop;
    static float speed = 1;
    static long loopA = -1, loopB = -1;   // A-B segment, both >=0 and B>A to be active
    static Runnable onState;
    private static boolean decoding;
    private static long duration, position, lastTick;
    private static int epoch;
    private static Context app;

    static boolean active() { return reader != null; }
    static boolean abActive() { return loopA>=0 && loopB>loopA; }

    static void restore(Context c) {
        app=c.getApplicationContext();
        loop=c.getSharedPreferences("clip",0).getBoolean("loop",true);
        String uri=c.getSharedPreferences("clip",0).getString("uri",null);
        if(uri!=null && !active()) {
            try { open(c,Uri.parse(uri),false); }
            catch(Exception e) { clear(c); }
        }
        speed=c.getSharedPreferences("clip",0).getFloat("speed",1);
    }
    static void clear(Context c) {
        playing=false; epoch++; main.removeCallbacks(tick);
        loopA=loopB=-1; speed=1;
        MediaMetadataRetriever old=reader; reader=null;
        if(old!=null)decoder.execute(()->{try{old.release();}catch(IOException ignored){}});
        c.getSharedPreferences("clip",0).edit().remove("uri").apply();
    }
    static void open(Context c,Uri uri,boolean autoplay) throws IOException {
        MediaMetadataRetriever next=new MediaMetadataRetriever();
        long length;
        Bitmap first;
        try {
            next.setDataSource(c,uri);
            length=Long.parseLong(next.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION));
            first=frame(next,0);
            if(length<=0 || first==null)throw new IOException("Unreadable video");
        } catch(Exception e) { next.release();throw new IOException(e); }
        clear(c); app=c.getApplicationContext(); reader=next; duration=length; position=0;
        Frames.source=first;
        Frames.publish(app);
        c.getSharedPreferences("clip",0).edit().putString("uri",uri.toString()).apply();
        if(autoplay && Frames.enabled)play();
    }
    private static Bitmap frame(MediaMetadataRetriever r,long millis) {
        return r.getScaledFrameAtTime(millis*1000,MediaMetadataRetriever.OPTION_CLOSEST,1280,960);
    }

    static long duration() { return duration; }
    static long position() { return position; }

    static void play() {
        if(!active()||playing)return;
        long lo=abActive()?loopA:0, hi=abActive()?loopB:duration;
        if(position>=hi||position<lo)position=lo;
        lastTick=SystemClock.elapsedRealtime();
        playing=true; main.post(tick); notifyState();
    }
    static void pause() {
        if(!playing)return;
        playing=false;epoch++;main.removeCallbacks(tick);notifyState();
    }
    static void restart() { pause();position=abActive()?loopA:0;play(); }
    /** Jump to a point and play from there. */
    static void playFrom(long ms) {
        if(!active())return;
        position=clampPos(ms);
        epoch++; main.removeCallbacks(tick);
        lastTick=SystemClock.elapsedRealtime();
        playing=true; main.post(tick); notifyState();
    }
    /** Move to a point and hold it, without playing (scrubbing, frame step). */
    static void seek(long ms) {
        if(!active())return;
        boolean wasPlaying=playing;
        playing=false; epoch++; main.removeCallbacks(tick);
        position=clampPos(ms);
        showOnce(position);
        if(wasPlaying)notifyState(); // reflect that it paused
    }
    static void step(int frames) { seek(position + frames*FRAME_MS); }

    static void setSpeed(float s) {
        speed=Math.max(0.1f,Math.min(4f,s));
        app.getSharedPreferences("clip",0).edit().putFloat("speed",speed).apply();
        notifyState();
    }
    static void toggleLoop() {
        loop=!loop;app.getSharedPreferences("clip",0).edit().putBoolean("loop",loop).apply();
        notifyState();
    }
    static void setA() { loopA=position; if(loopB<=loopA)loopB=-1; notifyState(); }
    static void setB() { if(position>Math.max(0,loopA)){loopB=position; if(loopA<0)loopA=0;} notifyState(); }
    static void clearAB() { loopA=loopB=-1; notifyState(); }

    private static long clampPos(long ms){ return Math.max(0,Math.min(Math.max(0,duration-1),ms)); }
    private static void notifyState(){if(onState!=null)onState.run();}

    /** Decode one frame at ms and show it, independent of the play loop. */
    private static void showOnce(long ms){
        int request=++epoch; MediaMetadataRetriever input=reader;
        decoder.execute(()->{
            Bitmap b; try { b=frame(input,ms); } catch(RuntimeException e){ b=null; }
            final Bitmap result=b;
            main.post(()->{ if(request!=epoch||result==null)return; Frames.source=result; Frames.render(app); });
        });
    }

    private static final Runnable tick=new Runnable() {
        public void run(){
            main.removeCallbacks(this);
            if(!playing||!active())return;
            if(decoding){main.postDelayed(this,20);return;}
            long now=SystemClock.elapsedRealtime();
            long advance=Math.round((now-lastTick)*speed); lastTick=now;
            position+=Math.max(0,advance);
            long lo=abActive()?loopA:0, hi=abActive()?loopB:duration;
            boolean end=false;
            if(position>=hi){
                if(abActive()||loop){ long span=Math.max(1,hi-lo); position=lo+((position-lo)%span); }
                else { position=duration; end=true; }
            }
            long sample=Math.min(position,Math.max(0,duration-1));
            int request=epoch; MediaMetadataRetriever input=reader; decoding=true;
            final boolean ending=end;
            decoder.execute(()->{
                Bitmap b;
                try { b=frame(input,sample); } catch(RuntimeException e){ b=null; }
                final Bitmap result=b;
                main.post(()->{
                    decoding=false;
                    if(request!=epoch)return;
                    if(result==null){
                        pause();Toast.makeText(app,"Video frame could not be decoded",Toast.LENGTH_SHORT).show();return;
                    }
                    Frames.source=result; Frames.render(app);
                    if(ending){playing=false;notifyState();}
                    else if(playing)main.postDelayed(tick,75);
                });
            });
        }
    };
}
