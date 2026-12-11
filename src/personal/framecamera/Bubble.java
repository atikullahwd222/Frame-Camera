package personal.framecamera;

import android.app.*;
import android.content.*;
import android.content.res.ColorStateList;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.view.*;
import android.widget.*;

public class Bubble extends Service {
    static volatile boolean running;
    private static Bubble instance;
    /** Redraws the card if it is open, e.g. after the library changes in Main. */
    static void refresh(){Bubble b=instance;if(b!=null&&b.expanded)b.render();}
    WindowManager wm;
    FrameLayout panel;
    WindowManager.LayoutParams params;
    boolean expanded;
    TextView readout;
    SeekBar scrub; TextView scrubTime; boolean dragging;
    final Handler ui=new Handler(Looper.getMainLooper());
    Runnable scrubTick;
    int dp(float n){return Ui.dp(this,n);}
    public IBinder onBind(Intent intent){return null;}

    public void onCreate(){
        super.onCreate();Frames.load(this);Library.load(this);running=true;instance=this;
        NotificationManager nm=getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("controls","Camera controls",NotificationManager.IMPORTANCE_LOW));
        startForeground(17,new Notification.Builder(this,"controls").setSmallIcon(android.R.drawable.ic_menu_camera)
            .setContentTitle("Frame Camera controls").setContentText("Tap the floating button to adjust the frame.").build());
        wm=getSystemService(WindowManager.class);
        params=new WindowManager.LayoutParams(-2,-2,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,PixelFormat.TRANSLUCENT);
        params.gravity=Gravity.TOP|Gravity.LEFT;params.x=dp(16);params.y=dp(120);
        panel=new FrameLayout(this);
        panel.setElevation(dp(10));
        Clip.onState=()->{if(expanded)render();};
        scrubTick=new Runnable(){ public void run(){
            if(!expanded||scrub==null)return;
            if(Clip.active()&&Clip.playing&&!dragging){
                long dur=Math.max(1,Clip.duration());
                scrub.setProgress((int)Math.min(dur,Clip.position()));
                if(scrubTime!=null)scrubTime.setText(time(Clip.position())+" / "+time(dur));
            }
            ui.postDelayed(this,250);
        }};
        render();wm.addView(panel,params);
    }

    /** Lets the given view drag the whole overlay; a tap without movement still clicks. */
    void draggable(View handle){
        handle.setOnTouchListener(new View.OnTouchListener(){
            float sx,sy;int ox,oy;boolean moved;
            public boolean onTouch(View v,MotionEvent e){
                switch(e.getActionMasked()){
                    case MotionEvent.ACTION_DOWN: sx=e.getRawX();sy=e.getRawY();ox=params.x;oy=params.y;moved=false;v.setPressed(true);return true;
                    case MotionEvent.ACTION_MOVE:
                        int dx=Math.round(e.getRawX()-sx),dy=Math.round(e.getRawY()-sy);
                        if(Math.abs(dx)+Math.abs(dy)>dp(6)){moved=true;v.setPressed(false);}
                        if(moved){params.x=Math.max(0,ox+dx);params.y=Math.max(0,oy+dy);wm.updateViewLayout(panel,params);}
                        return true;
                    case MotionEvent.ACTION_UP:
                        v.setPressed(false);
                        if(!moved){v.performClick();return true;}
                        if(getSharedPreferences("ui",0).getBoolean("snap",false)){
                            int screenW=getResources().getDisplayMetrics().widthPixels;
                            int pw=panel.getWidth();
                            params.x=(params.x+pw/2 < screenW/2)?0:Math.max(0,screenW-pw);
                            wm.updateViewLayout(panel,params);
                        }
                        return true;
                    case MotionEvent.ACTION_CANCEL: v.setPressed(false);return true;
                }
                return true;
            }
        });
    }

    void render(){
        panel.removeAllViews();
        readout=null; scrub=null; scrubTime=null;
        panel.setAlpha(Math.max(40,getSharedPreferences("ui",0).getInt("alpha",100))/100f);
        if(expanded)renderPanel();else renderBubble();
    }

    // ---- Collapsed: a round button with a status dot ----
    void renderBubble(){
        int size=dp(56);
        FrameLayout bubble=new FrameLayout(this);
        GradientDrawable bg=Ui.circle(Ui.PANEL);bg.setStroke(Math.max(1,dp(1)),Ui.LINE);
        bubble.setBackground(Ui.press(bg,Ui.RIPPLE));bubble.setClickable(true);
        panel.addView(bubble,new FrameLayout.LayoutParams(size,size));

        View ring=new View(this);GradientDrawable r=Ui.circle(0);r.setStroke(dp(2),Ui.TEXT);ring.setBackground(r);
        bubble.addView(ring,new FrameLayout.LayoutParams(dp(22),dp(22),Gravity.CENTER));
        View core=new View(this);core.setBackground(Ui.circle(Ui.TEXT));
        bubble.addView(core,new FrameLayout.LayoutParams(dp(8),dp(8),Gravity.CENTER));

        View dot=new View(this);GradientDrawable d=Ui.circle(Frames.enabled?Ui.LIVE:Ui.IDLE);d.setStroke(dp(2),Ui.PANEL);dot.setBackground(d);
        FrameLayout.LayoutParams dl=new FrameLayout.LayoutParams(dp(14),dp(14),Gravity.TOP|Gravity.END);dl.setMargins(0,dp(6),dp(6),0);
        bubble.addView(dot,dl);

        bubble.setOnClickListener(v->{expanded=true;render();});
        draggable(bubble);
    }

    // ---- Expanded: the control card (fixed header + scrollable content) ----
    void renderPanel(){
        LinearLayout card=new LinearLayout(this);card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Ui.outline(this,Ui.PANEL,Ui.LINE,24));
        card.setPadding(dp(16),dp(14),dp(16),dp(16));
        panel.addView(card,new FrameLayout.LayoutParams(dp(300),-2));

        // Header: drag handle with title, feed switch, collapse.
        LinearLayout header=new LinearLayout(this);header.setGravity(Gravity.CENTER_VERTICAL);card.addView(header);
        LinearLayout handle=new LinearLayout(this);handle.setGravity(Gravity.CENTER_VERTICAL);
        handle.setPadding(0,dp(6),0,dp(6));
        View dot=new View(this);dot.setBackground(Ui.circle(Frames.enabled?Ui.LIVE:Ui.IDLE));
        handle.addView(dot,new LinearLayout.LayoutParams(dp(8),dp(8)));
        TextView title=Ui.text(this,Frames.enabled?"Live":"Feed off",15,Ui.TEXT,Ui.MEDIUM);title.setPadding(dp(9),0,0,0);
        handle.addView(title);
        header.addView(handle,new LinearLayout.LayoutParams(0,-2,1));
        draggable(handle);
        header.addView(feedSwitch());
        TextView close=Ui.tap(this,Ui.glyph("✕"),14,Ui.MUTED,Ui.circle(Ui.SURFACE_2),Ui.RIPPLE);
        LinearLayout.LayoutParams cl=new LinearLayout.LayoutParams(dp(32),dp(32));cl.leftMargin=dp(10);
        header.addView(close,cl);close.setOnClickListener(v->{expanded=false;render();});

        // Scrollable content below the header, capped so the card never exceeds the screen.
        final int maxH=(int)(getResources().getDisplayMetrics().heightPixels*0.78f);
        ScrollView sv=new ScrollView(this){
            protected void onMeasure(int wSpec,int hSpec){
                super.onMeasure(wSpec,MeasureSpec.makeMeasureSpec(maxH,MeasureSpec.AT_MOST));
            }
        };
        sv.setVerticalScrollBarEnabled(false);
        card.addView(sv,new LinearLayout.LayoutParams(-1,-2));
        LinearLayout content=new LinearLayout(this);content.setOrientation(LinearLayout.VERTICAL);sv.addView(content);

        mediaStrip(content);

        if(!Frames.enabled){
            TextView off=Ui.text(this,"The camera shows its own live feed. Turn the feed on to restore your media and framing.",13,Ui.MUTED,Ui.REGULAR);
            off.setLineSpacing(0,1.25f);off.setPadding(0,dp(12),0,dp(2));content.addView(off);
            return;
        }

        // Orientation.
        LinearLayout seg=new LinearLayout(this);seg.setBackground(Ui.shape(this,Ui.SURFACE_2,14));
        seg.setPadding(dp(3),dp(3),dp(3),dp(3));
        content.addView(seg,spaced(-1,dp(42),14));
        segment(seg,"Portrait",Frames.portrait,()->orient(true));
        segment(seg,"Landscape",!Frames.portrait,()->orient(false));

        // Playback, for video sources.
        if(Clip.active()){
            LinearLayout play=new LinearLayout(this);content.addView(play,spaced(-1,dp(44),10));
            tool(play,"«","Step back one frame",false,()->Clip.step(-1));
            tool(play,Ui.glyph(Clip.playing?"❚❚":"▶"),Clip.playing?"Pause":"Play",false,()->{if(Clip.playing)Clip.pause();else Clip.play();});
            tool(play,"»","Step forward one frame",false,()->Clip.step(1));

            scrubber(content);

            LinearLayout play2=new LinearLayout(this);content.addView(play2,spaced(-1,dp(44),8));
            tool(play2,Ui.glyph("⟲"),"Restart",false,Clip::restart);
            tool(play2,Ui.glyph("∞"),Clip.loop?"Loop on":"Loop off",Clip.loop,Clip::toggleLoop);
            tool(play2,String.format(java.util.Locale.US,"%.1f×",Clip.speed),"Playback speed",Clip.speed!=1,this::cycleSpeed);

            LinearLayout ab=new LinearLayout(this);content.addView(ab,spaced(-1,dp(40),8));
            tool(ab,Clip.loopA>=0?"A "+time(Clip.loopA):"Set A","Segment start",Clip.loopA>=0,Clip::setA);
            tool(ab,Clip.abActive()?"B "+time(Clip.loopB):"Set B","Segment end",Clip.abActive(),Clip::setB);
            tool(ab,Ui.glyph("A–B ✕"),"Clear segment",false,Clip::clearAB);

            jumpPoints(content);
        }

        // Gesture pad.
        FrameLayout pad=new FrameLayout(this);
        GradientDrawable padBg=Ui.shape(this,Ui.SURFACE,16);padBg.setStroke(Math.max(1,dp(1)),Ui.LINE,dp(5),dp(4));
        pad.setBackground(padBg);
        content.addView(pad,spaced(-1,dp(120),10));
        View h=new View(this);h.setBackgroundColor(Ui.LINE);pad.addView(h,new FrameLayout.LayoutParams(dp(18),Math.max(1,dp(1)),Gravity.CENTER));
        View vline=new View(this);vline.setBackgroundColor(Ui.LINE);pad.addView(vline,new FrameLayout.LayoutParams(Math.max(1,dp(1)),dp(18),Gravity.CENTER));
        TextView hint=Ui.text(this,"Drag to pan · pinch to zoom",12,Ui.MUTED,Ui.REGULAR);
        FrameLayout.LayoutParams hl=new FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.START);hl.setMargins(dp(12),0,0,dp(10));
        pad.addView(hint,hl);
        readout=Ui.text(this,"",12,Ui.TEXT,Ui.MEDIUM);
        FrameLayout.LayoutParams rl=new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.END);rl.setMargins(0,dp(10),dp(12),0);
        pad.addView(readout,rl);updateReadout();

        ScaleGestureDetector scale=new ScaleGestureDetector(this,new ScaleGestureDetector.SimpleOnScaleGestureListener(){
            public boolean onScale(ScaleGestureDetector d){zoom(d.getScaleFactor());return true;}
        });
        pad.setOnTouchListener(new View.OnTouchListener(){
            float lastX,lastY;boolean single;
            public boolean onTouch(View v,MotionEvent e){
                scale.onTouchEvent(e);
                if(e.getActionMasked()==MotionEvent.ACTION_MOVE && single && e.getPointerCount()==1){
                    Frames.x=clamp(Frames.x+(e.getX()-lastX)/dp(200),-1,1);
                    Frames.y=clamp(Frames.y+(e.getY()-lastY)/dp(200),-1,1);Frames.publish(Bubble.this);
                }
                lastX=e.getX();lastY=e.getY();single=e.getPointerCount()==1;return true;
            }
        });

        // Transform tools.
        LinearLayout row=new LinearLayout(this);content.addView(row,spaced(-1,dp(44),10));
        tool(row,"−","Zoom out",false,()->zoom(0.83f));
        tool(row,"+","Zoom in",false,()->zoom(1.2f));
        tool(row,Ui.glyph("↻"),"Rotate 90°",false,()->{Frames.angle=(Frames.angle+90)%360;Frames.publish(this);updateReadout();});
        tool(row,Ui.glyph("⇋"),"Mirror",Frames.flip,()->{Frames.flip=!Frames.flip;Frames.publish(this);render();});
        tool(row,"Reset","Reset framing",false,()->{Frames.reset();Frames.publish(this);render();});

        TextView change=Ui.tap(this,"Manage library",13,Ui.MUTED,Ui.shape(this,0,12),Ui.RIPPLE);
        content.addView(change,spaced(-1,dp(36),8));
        change.setOnClickListener(v->openMain());
    }

    void scrubber(LinearLayout content){
        final long dur=Math.max(1,Clip.duration());
        scrubTime=Ui.text(this,time(Clip.position())+" / "+time(dur),12,Ui.MUTED,Ui.REGULAR);
        scrubTime.setPadding(dp(2),0,0,0);
        content.addView(scrubTime,spaced(-1,-2,8));
        SeekBar sb=new SeekBar(this);
        sb.setMax((int)dur); sb.setProgress((int)Math.min(dur,Clip.position()));
        sb.setProgressTintList(ColorStateList.valueOf(Ui.TEXT));
        sb.setThumbTintList(ColorStateList.valueOf(Ui.TEXT));
        sb.setProgressBackgroundTintList(ColorStateList.valueOf(Ui.SURFACE_2));
        content.addView(sb,spaced(-1,-2,2));
        scrub=sb;
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            boolean wasPlaying;
            public void onStartTrackingTouch(SeekBar s){dragging=true;wasPlaying=Clip.playing;if(Clip.playing)Clip.pause();}
            public void onProgressChanged(SeekBar s,int v,boolean fromUser){if(fromUser){Clip.seek(v);if(scrubTime!=null)scrubTime.setText(time(v)+" / "+time(dur));}}
            public void onStopTrackingTouch(SeekBar s){dragging=false;if(wasPlaying)Clip.playFrom(s.getProgress());}
        });
        ui.removeCallbacks(scrubTick); ui.postDelayed(scrubTick,250);
    }

    void cycleSpeed(){
        float[] s={0.5f,1f,1.5f,2f}; int i=0;
        for(int k=0;k<s.length;k++) if(Math.abs(Clip.speed-s[k])<0.01f){i=k;break;}
        Clip.setSpeed(s[(i+1)%s.length]);
    }

    void mediaStrip(LinearLayout content){
        if(Library.items.isEmpty())return;
        HorizontalScrollView scroll=new HorizontalScrollView(this);scroll.setHorizontalScrollBarEnabled(false);
        content.addView(scroll,spaced(-1,dp(52),12));
        LinearLayout row=new LinearLayout(this);scroll.addView(row);
        int size=dp(52);
        for(Library.Item it:Library.items){
            View tile=Tiles.tile(this,it,it.id.equals(Library.current),size,14);
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(size,size);lp.rightMargin=dp(8);
            row.addView(tile,lp);
            tile.setOnClickListener(v->{
                try{Library.activate(this,it);}
                catch(Exception e){Toast.makeText(this,"That item can no longer be read",Toast.LENGTH_SHORT).show();}
                render();
            });
        }
        TextView add=Ui.tap(this,"+",20,Ui.MUTED,Ui.outline(this,0,Ui.LINE,14),Ui.RIPPLE);
        add.setContentDescription("Add photos or videos");
        row.addView(add,new LinearLayout.LayoutParams(size,size));
        add.setOnClickListener(v->openMain());
        int index=Library.currentIndex();
        if(index>0)scroll.post(()->{View t=row.getChildAt(index);if(t!=null)scroll.scrollTo(Math.max(0,t.getLeft()-dp(60)),0);});
    }

    void openMain(){
        expanded=false;render();startActivity(new Intent(this,Main.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP));
    }

    /** Pin the current spot and jump back to any saved point, for the active video. */
    void jumpPoints(LinearLayout content){
        LinearLayout head=new LinearLayout(this);head.setGravity(Gravity.CENTER_VERTICAL);
        content.addView(head,spaced(-1,-2,10));
        TextView label=Ui.text(this,"Jump points",12,Ui.MUTED,Ui.MEDIUM);
        head.addView(label,new LinearLayout.LayoutParams(0,-2,1));
        TextView pin=Ui.tap(this,"Pin spot",12,Ui.ON_LIGHT,Ui.shape(this,Ui.TEXT,99),0x22000000);
        pin.setPadding(dp(14),dp(8),dp(14),dp(8));
        head.addView(pin);
        pin.setOnClickListener(v->{
            long pos=Clip.position();
            boolean added=Library.addMark(this,pos);
            Toast.makeText(this,(added?"Pinned ":"Already pinned near ")+time(pos),Toast.LENGTH_SHORT).show();
            if(added)render();
        });

        java.util.List<Integer> marks=Library.marks();
        if(marks.isEmpty()){
            TextView hint=Ui.text(this,"Pin the current spot to jump back and play from it.",12,Ui.MUTED,Ui.REGULAR);
            hint.setPadding(0,dp(8),0,0);content.addView(hint);
            return;
        }
        HorizontalScrollView scroll=new HorizontalScrollView(this);scroll.setHorizontalScrollBarEnabled(false);
        content.addView(scroll,spaced(-1,-2,8));
        LinearLayout row=new LinearLayout(this);scroll.addView(row);
        for(int ms:marks){
            final int m=ms;
            TextView chip=Ui.tap(this,Ui.glyph("▸ ")+time(m),13,Ui.TEXT,Ui.shape(this,Ui.SURFACE_2,99),Ui.RIPPLE);
            chip.setPadding(dp(14),dp(9),dp(14),dp(9));
            chip.setContentDescription("Play from "+time(m)+", long press to remove");
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-2,-2);lp.rightMargin=dp(8);
            row.addView(chip,lp);
            chip.setOnClickListener(v->Clip.playFrom(m));
            chip.setOnLongClickListener(v->{
                Library.removeMark(this,m);render();
                Toast.makeText(this,"Removed "+time(m),Toast.LENGTH_SHORT).show();return true;
            });
        }
    }

    /** m:ss, or seconds with a tenth for clips under ten seconds. */
    String time(long ms){
        long d=Clip.duration();
        if(d>0 && d<10000)return String.format(java.util.Locale.US,"%.1fs",ms/1000f);
        long s=Math.round(ms/1000.0);
        return String.format(java.util.Locale.US,"%d:%02d",s/60,s%60);
    }

    View feedSwitch(){
        boolean on=Frames.enabled;
        FrameLayout track=new FrameLayout(this);
        track.setBackground(Ui.press(Ui.shape(this,on?Ui.LIVE:Ui.SURFACE_2,99),Ui.RIPPLE));
        track.setClickable(true);track.setContentDescription(on?"Disable feed":"Enable feed");
        View knob=new View(this);knob.setBackground(Ui.circle(on?Ui.ON_LIGHT:Ui.MUTED));
        FrameLayout.LayoutParams kl=new FrameLayout.LayoutParams(dp(20),dp(20),Gravity.CENTER_VERTICAL|(on?Gravity.END:Gravity.START));
        kl.setMargins(dp(4),0,dp(4),0);track.addView(knob,kl);
        track.setOnClickListener(v->{Frames.toggleFeed(this);render();});
        track.setLayoutParams(new LinearLayout.LayoutParams(dp(48),dp(28)));
        return track;
    }

    void segment(LinearLayout seg,String text,boolean selected,Runnable action){
        TextView v=Ui.tap(this,text,13,selected?Ui.ON_LIGHT:Ui.MUTED,Ui.shape(this,selected?Ui.TEXT:0,11),Ui.RIPPLE);
        seg.addView(v,new LinearLayout.LayoutParams(0,-1,1));
        v.setOnClickListener(w->action.run());
    }

    void tool(LinearLayout row,String text,String description,boolean active,Runnable action){
        float sp=text.length()>2?13:(text.startsWith("↻")||text.startsWith("⟲")?22:18);
        TextView v=Ui.tap(this,text,sp,active?Ui.ON_LIGHT:Ui.TEXT,Ui.shape(this,active?Ui.TEXT:Ui.SURFACE_2,12),Ui.RIPPLE);
        v.setContentDescription(description);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-1,1);
        if(row.getChildCount()>0)lp.leftMargin=dp(8);
        row.addView(v,lp);v.setOnClickListener(w->action.run());
    }

    LinearLayout.LayoutParams spaced(int w,int h,float topDp){
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(w,h);lp.topMargin=dp(topDp);return lp;
    }

    void updateReadout(){
        if(readout==null)return;
        readout.setText(String.format(java.util.Locale.US,"%.1f×  ·  %d°",Frames.zoom,Frames.angle));
    }

    void orient(boolean portrait){Frames.portrait=portrait;Frames.publish(this);render();}
    static float clamp(float n,float low,float high){return Math.max(low,Math.min(high,n));}
    void zoom(float ratio){Frames.zoom=clamp(Frames.zoom*ratio,0.15f,8f);Frames.publish(this);updateReadout();}
    public void onDestroy(){running=false;instance=null;Clip.onState=null;ui.removeCallbacks(scrubTick);if(panel!=null)wm.removeView(panel);super.onDestroy();}
}
