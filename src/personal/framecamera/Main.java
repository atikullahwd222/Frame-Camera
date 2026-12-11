package personal.framecamera;

import android.app.*;
import android.os.*;
import android.content.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.util.ArrayList;
import java.util.List;

public class Main extends Activity {
    ImageView preview;
    TextView status, empty, kind, live, primary, count;
    LinearLayout strip;
    HorizontalScrollView stripScroll;
    boolean busy;
    int dp(float n){return Ui.dp(this,n);}

    public void onCreate(Bundle saved){
        super.onCreate(saved); Frames.load(this); Library.load(this); Frames.publish(this);
        Window w=getWindow();
        w.setStatusBarColor(Ui.BG); w.setNavigationBarColor(Ui.BG);

        LinearLayout box=new LinearLayout(this); box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundColor(Ui.BG); box.setPadding(dp(24),dp(20),dp(24),dp(24)); box.setFitsSystemWindows(true);
        setContentView(box);

        // Top bar: wordmark and live status.
        LinearLayout top=new LinearLayout(this); top.setGravity(Gravity.CENTER_VERTICAL); box.addView(top);
        TextView mark=Ui.text(this,"FRAME CAMERA",12,Ui.MUTED,Ui.MEDIUM); mark.setLetterSpacing(0.16f);
        top.addView(mark,new LinearLayout.LayoutParams(0,-2,1));
        live=Ui.text(this,"",12,Ui.TEXT,Ui.MEDIUM); live.setGravity(Gravity.CENTER_VERTICAL);
        live.setPadding(dp(12),dp(7),dp(12),dp(7)); live.setBackground(Ui.shape(this,Ui.SURFACE,99));
        live.setCompoundDrawablePadding(dp(7)); top.addView(live);
        TextView gear=Ui.tap(this,Ui.glyph("⚙"),16,Ui.TEXT,Ui.circle(Ui.SURFACE),Ui.RIPPLE);
        gear.setContentDescription("Settings");
        LinearLayout.LayoutParams gl=new LinearLayout.LayoutParams(dp(36),dp(36)); gl.leftMargin=dp(10);
        top.addView(gear,gl); gear.setOnClickListener(v->settingsDialog());

        TextView title=Ui.text(this,"Virtual back camera",30,Ui.TEXT,Ui.MEDIUM);
        title.setLetterSpacing(-0.02f); title.setPadding(0,dp(28),0,dp(8)); box.addView(title);
        status=Ui.text(this,"",15,Ui.MUTED,Ui.REGULAR); status.setLineSpacing(0,1.25f); box.addView(status);

        // Preview of the active item. Tapping it adds media.
        FrameLayout card=new FrameLayout(this);
        card.setBackground(Ui.press(Ui.shape(this,Ui.SURFACE,28),Ui.RIPPLE)); card.setClipToOutline(true);
        card.setOnClickListener(v->{ if(Frames.source==null)addMenu(); else if(Library.current()!=null)editItem(Library.current()); else addMenu(); });
        LinearLayout.LayoutParams cardLp=new LinearLayout.LayoutParams(-1,0,1); cardLp.setMargins(0,dp(24),0,dp(18));
        box.addView(card,cardLp);
        preview=new ImageView(this); preview.setScaleType(ImageView.ScaleType.FIT_CENTER);
        int inset=dp(14); preview.setPadding(inset,inset,inset,inset);
        card.addView(preview,new FrameLayout.LayoutParams(-1,-1));

        empty=Ui.text(this,"+\n\nAdd photos or videos",15,Ui.MUTED,Ui.REGULAR); empty.setGravity(Gravity.CENTER);
        empty.setLineSpacing(0,1.1f);
        card.addView(empty,new FrameLayout.LayoutParams(-2,-2,Gravity.CENTER));

        kind=Ui.text(this,"",12,Ui.TEXT,Ui.MEDIUM); kind.setLetterSpacing(0.04f);
        kind.setPadding(dp(12),dp(7),dp(12),dp(7)); kind.setBackground(Ui.shape(this,0xB3000000,99));
        FrameLayout.LayoutParams kindLp=new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.START); kindLp.setMargins(dp(26),dp(26),0,0);
        card.addView(kind,kindLp);

        // Library strip.
        LinearLayout libHead=new LinearLayout(this); libHead.setGravity(Gravity.CENTER_VERTICAL); box.addView(libHead);
        TextView libTitle=Ui.text(this,"Library",13,Ui.TEXT,Ui.MEDIUM); libHead.addView(libTitle,new LinearLayout.LayoutParams(0,-2,1));
        count=Ui.text(this,"",12,Ui.MUTED,Ui.REGULAR); libHead.addView(count);
        stripScroll=new HorizontalScrollView(this); stripScroll.setHorizontalScrollBarEnabled(false); stripScroll.setClipToPadding(false);
        LinearLayout.LayoutParams sl=new LinearLayout.LayoutParams(-1,dp(64)); sl.setMargins(0,dp(10),0,dp(20));
        box.addView(stripScroll,sl);
        strip=new LinearLayout(this); stripScroll.addView(strip);

        // Action.
        primary=Ui.tap(this,"",16,Ui.ON_LIGHT,Ui.shape(this,Ui.TEXT,99),0x22000000);
        box.addView(primary,new LinearLayout.LayoutParams(-1,dp(56)));
        primary.setOnClickListener(v->{if(Bubble.running)stopControls();else showBubble();});

        refresh(null);
        handleShare(getIntent());
    }

    protected void onResume(){super.onResume();refresh(null);}

    void refresh(String message){
        boolean has=Frames.source!=null;
        preview.setImageBitmap(Frames.source);
        empty.setVisibility(has?View.GONE:View.VISIBLE);
        kind.setVisibility(has?View.VISIBLE:View.GONE);
        kind.setText(Clip.active()?"VIDEO":"PHOTO");

        boolean on=Bubble.running;
        live.setText(on?(Frames.enabled?"Live":"Paused"):"Idle");
        GradientDrawable dot=Ui.circle(on&&Frames.enabled?Ui.LIVE:Ui.IDLE);
        dot.setSize(dp(7),dp(7)); live.setCompoundDrawablesRelativeWithIntrinsicBounds(dot,null,null,null);

        int n=Library.items.size();
        count.setText(n==0?"Empty":n+(n==1?" item":" items"));
        buildStrip();

        primary.setText(on?"Stop floating controls":"Start floating controls");
        if(message!=null)status.setText(message);
        else if(busy)status.setText("Adding to library…");
        else if(!has)status.setText("Add images or clips, then switch between them while the camera is open.");
        else if(on)status.setText("Controls are on screen. Switch media from the floating card.");
        else if(n>1)status.setText("Tap an item to make it live. Long-press for options.");
        else status.setText("Ready. Start the floating controls, then open the camera app.");
        Bubble.refresh();
    }

    void buildStrip(){
        strip.removeAllViews();
        int size=dp(64);
        for(Library.Item it:Library.items){
            View tile=Tiles.tile(this,it,it.id.equals(Library.current),size,18);
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(size,size); lp.rightMargin=dp(10);
            strip.addView(tile,lp);
            tile.setOnClickListener(v->{
                try{Library.activate(this,it);refresh(null);}
                catch(Exception e){refresh("That item can no longer be read. Long-press to remove it.");}
            });
            tile.setOnLongClickListener(v->{itemMenu(it);return true;});
        }
        TextView add=Ui.tap(this,"+",24,Ui.TEXT,Ui.outline(this,0,Ui.LINE,18),Ui.RIPPLE);
        add.setContentDescription("Add media");
        strip.addView(add,new LinearLayout.LayoutParams(size,size));
        add.setOnClickListener(v->addMenu());
        int index=Library.currentIndex();
        if(index>=0)stripScroll.post(()->{View t=strip.getChildAt(index);if(t!=null)stripScroll.smoothScrollTo(Math.max(0,t.getLeft()-dp(64)),0);});
    }

    void confirmRemove(Library.Item it){
        new AlertDialog.Builder(this,android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("Remove from library?")
            .setMessage(it.video?"The video file stays on the device.":"The original photo stays on the device.")
            .setNegativeButton("Cancel",null)
            .setPositiveButton("Remove",(d,b)->{Library.remove(this,it);refresh(null);})
            .show();
    }

    // ---- menus & dialogs ----

    void addMenu(){
        new AlertDialog.Builder(this,android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("Add to library")
            .setItems(new String[]{"Photos or videos…","Test pattern…"},(d,which)->{
                if(which==0)pick(); else patternMenu();
            }).show();
    }

    void patternMenu(){
        new AlertDialog.Builder(this,android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("Add test pattern")
            .setItems(Patterns.NAMES,(d,which)->{
                try{Library.Item it=Library.addPattern(this,which); Library.activate(this,it);}
                catch(Exception e){refresh("Could not create the pattern.");return;}
                refresh("Added "+Patterns.NAMES[which]+".");
            }).show();
    }

    void itemMenu(Library.Item it){
        String star=it.fav?"Unstar":"Star";
        String[] options={"Make live","Edit & adjust…","Rename…",star,"Duplicate","Move left","Move right","Remove"};
        new AlertDialog.Builder(this,android.R.style.Theme_Material_Dialog_Alert)
            .setTitle(Library.name(it))
            .setItems(options,(d,which)->{
                try{
                    switch(which){
                        case 0: Library.activate(this,it); refresh(null); break;
                        case 1: editItem(it); break;
                        case 2: renameDialog(it); break;
                        case 3: Library.toggleFav(this,it); refresh(null); break;
                        case 4: Library.duplicate(this,it); refresh("Duplicated."); break;
                        case 5: Library.move(this,it,-1); refresh(null); break;
                        case 6: Library.move(this,it,1); refresh(null); break;
                        case 7: confirmRemove(it); break;
                    }
                }catch(Exception e){refresh("That action could not be completed.");}
            }).show();
    }

    void renameDialog(Library.Item it){
        EditText input=new EditText(this);
        input.setText(it.label==null?"":it.label);
        input.setHint("Name"); input.setSingleLine(true);
        int p=dp(20);
        FrameLayout wrap=new FrameLayout(this); wrap.setPadding(p,dp(8),p,0); wrap.addView(input);
        new AlertDialog.Builder(this,android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("Rename").setView(wrap)
            .setNegativeButton("Cancel",null)
            .setPositiveButton("Save",(d,b)->{Library.setLabel(this,it,input.getText().toString());refresh(null);})
            .show();
    }

    /** Live framing & image adjustments for one item. */
    void editItem(Library.Item it){
        try{ Library.activate(this,it); }catch(Exception e){ refresh("That item can no longer be read."); return; }
        refresh(null);
        LinearLayout col=dialogColumn();
        col.addView(toggleRow("Mirror (flip)",Frames.flip,on->{Frames.flip=on;apply();}));
        col.addView(segRow("Fit",new String[]{"Auto","Fill","Fit"},Frames.fit,i->{Frames.fit=i;apply();}));
        col.addView(slider("Rotation",0,359,Frames.angle,v->{Frames.angle=v;apply();}));
        col.addView(slider("Zoom",15,800,Math.round(Frames.zoom*100),v->{Frames.zoom=v/100f;apply();}));
        col.addView(slider("Brightness",-100,100,Math.round(Frames.bright*100),v->{Frames.bright=v/100f;apply();}));
        col.addView(slider("Contrast",0,200,Math.round(Frames.contrast*100),v->{Frames.contrast=v/100f;apply();}));
        col.addView(slider("Saturation",0,200,Math.round(Frames.sat*100),v->{Frames.sat=v/100f;apply();}));
        new AlertDialog.Builder(this,android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("Edit · "+Library.name(it))
            .setView(wrapScroll(col))
            .setNeutralButton("Reset all",(d,b)->{Frames.reset();Frames.resetAdjust();apply();Library.remember(this);refresh(null);})
            .setPositiveButton("Done",(d,b)->{Library.remember(this);refresh(null);})
            .setOnDismissListener(d->{Library.remember(this);refresh(null);})
            .show();
    }

    void apply(){ Frames.publish(this); preview.setImageBitmap(Frames.source); }

    void settingsDialog(){
        LinearLayout col=dialogColumn();
        col.addView(toggleRow("Timestamp overlay on feed",Frames.stamp,on->{Frames.stamp=on;Frames.publish(this);}));
        android.content.SharedPreferences ui=getSharedPreferences("ui",0);
        col.addView(toggleRow("Snap overlay to screen edge",ui.getBoolean("snap",false),on->ui.edit().putBoolean("snap",on).apply()));
        col.addView(slider("Overlay opacity",40,100,ui.getInt("alpha",100),v->{ui.edit().putInt("alpha",v).apply();Bubble.refresh();}));
        TextView info=Ui.text(this,bridgeStatus()+"\n\nScript control (adb):\nadb shell am broadcast -n personal.framecamera/.Control -e cmd next\ncmds: next, prev, feed_on, feed_off, portrait, landscape, play, pause, reset, select (-e cmd select --ei index N)",12,Ui.MUTED,Ui.REGULAR);
        info.setLineSpacing(0,1.3f); info.setPadding(0,dp(8),0,0); col.addView(info);
        new AlertDialog.Builder(this,android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("Settings").setView(wrapScroll(col))
            .setPositiveButton("Done",null).show();
    }

    String bridgeStatus(){
        String rev="—";
        try{ rev=new String(java.nio.file.Files.readAllBytes(new java.io.File(getFilesDir(),"revision").toPath()),"UTF-8"); }catch(Exception ignored){}
        return "Last published revision: "+rev+"\nThe host bridge runs on the Mac and pushes frames to the emulator. If the camera is frozen, check the bridge Terminal.";
    }

    // ---- small dialog view helpers ----

    interface IntSink{ void v(int n); }
    interface BoolSink{ void v(boolean on); }

    LinearLayout dialogColumn(){
        LinearLayout col=new LinearLayout(this); col.setOrientation(LinearLayout.VERTICAL);
        int p=dp(22); col.setPadding(p,dp(8),p,dp(4)); return col;
    }
    ScrollView wrapScroll(View v){ ScrollView s=new ScrollView(this); s.addView(v); return s; }

    View slider(String name,int min,int max,int val,IntSink sink){
        LinearLayout box=new LinearLayout(this); box.setOrientation(LinearLayout.VERTICAL); box.setPadding(0,dp(10),0,dp(2));
        LinearLayout head=new LinearLayout(this);
        TextView label=Ui.text(this,name,13,Ui.TEXT,Ui.MEDIUM); head.addView(label,new LinearLayout.LayoutParams(0,-2,1));
        TextView valTv=Ui.text(this,String.valueOf(val),13,Ui.MUTED,Ui.REGULAR); head.addView(valTv);
        box.addView(head);
        SeekBar sb=new SeekBar(this); sb.setMax(max-min); sb.setProgress(Math.max(0,Math.min(max-min,val-min)));
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar s,int p,boolean u){int v=p+min; valTv.setText(String.valueOf(v)); if(u)sink.v(v);}
            public void onStartTrackingTouch(SeekBar s){}
            public void onStopTrackingTouch(SeekBar s){}
        });
        box.addView(sb);
        return box;
    }

    View toggleRow(String name,boolean on,BoolSink sink){
        LinearLayout row=new LinearLayout(this); row.setGravity(Gravity.CENTER_VERTICAL); row.setPadding(0,dp(10),0,dp(2));
        TextView label=Ui.text(this,name,13,Ui.TEXT,Ui.MEDIUM); row.addView(label,new LinearLayout.LayoutParams(0,-2,1));
        Switch sw=new Switch(this); sw.setChecked(on); sw.setOnCheckedChangeListener((b,v)->sink.v(v));
        row.addView(sw);
        return row;
    }

    View segRow(String name,String[] opts,int sel,IntSink sink){
        LinearLayout row=new LinearLayout(this); row.setGravity(Gravity.CENTER_VERTICAL); row.setPadding(0,dp(10),0,dp(2));
        TextView label=Ui.text(this,name,13,Ui.TEXT,Ui.MEDIUM); row.addView(label,new LinearLayout.LayoutParams(0,-2,1));
        LinearLayout seg=new LinearLayout(this); seg.setBackground(Ui.shape(this,Ui.SURFACE_2,10)); seg.setPadding(dp(2),dp(2),dp(2),dp(2));
        final TextView[] cells=new TextView[opts.length];
        for(int i=0;i<opts.length;i++){
            final int idx=i;
            TextView c=Ui.tap(this,opts[i],12,i==sel?Ui.ON_LIGHT:Ui.MUTED,Ui.shape(this,i==sel?Ui.TEXT:0,8),Ui.RIPPLE);
            c.setPadding(dp(12),dp(6),dp(12),dp(6)); cells[i]=c;
            seg.addView(c);
            c.setOnClickListener(v->{ for(int k=0;k<cells.length;k++){ boolean s=k==idx; cells[k].setTextColor(s?Ui.ON_LIGHT:Ui.MUTED); cells[k].setBackground(Ui.press(Ui.shape(this,s?Ui.TEXT:0,8),Ui.RIPPLE)); } sink.v(idx); });
        }
        row.addView(seg);
        return row;
    }

    void pick(){
        if(busy)return;
        Intent pick=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
            .putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"image/*","video/*"})
            .putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true);
        startActivityForResult(pick,1);
    }

    void stopControls(){stopService(new Intent(this,Bubble.class));Bubble.running=false;refresh(null);}

    void showBubble(){
        if(Frames.source==null){refresh("Add a photo or video first.");return;}
        if(!Settings.canDrawOverlays(this)){
            startActivityForResult(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:"+getPackageName())),2);return;
        }
        startForegroundService(new Intent(this,Bubble.class));moveTaskToBack(true);
    }

    protected void onActivityResult(int req,int result,Intent data){
        super.onActivityResult(req,result,data);
        if(req==2 && Settings.canDrawOverlays(this)){showBubble();return;}
        if(req!=1||result!=RESULT_OK||data==null)return;
        List<Uri> uris=new ArrayList<>();
        if(data.getClipData()!=null)for(int i=0;i<data.getClipData().getItemCount();i++)uris.add(data.getClipData().getItemAt(i).getUri());
        else if(data.getData()!=null)uris.add(data.getData());
        importUris(uris);
    }

    protected void onNewIntent(Intent intent){ super.onNewIntent(intent); setIntent(intent); handleShare(intent); }

    /** Accepts images/videos shared into the app from other apps. */
    void handleShare(Intent intent){
        if(intent==null)return;
        String action=intent.getAction();
        List<Uri> uris=new ArrayList<>();
        if(Intent.ACTION_SEND.equals(action)){
            Uri u=intent.getParcelableExtra(Intent.EXTRA_STREAM); if(u!=null)uris.add(u);
        }else if(Intent.ACTION_SEND_MULTIPLE.equals(action)){
            ArrayList<Uri> list=intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM); if(list!=null)uris.addAll(list);
        }
        if(!uris.isEmpty())importUris(uris);
    }

    void importUris(List<Uri> uris){
        if(uris.isEmpty())return;
        busy=true; refresh(null);
        Context app=getApplicationContext();
        new Thread(()->{
            List<Library.Item> added=new ArrayList<>(); int failed=0;
            for(Uri u:uris){try{added.add(Library.prepare(app,u));}catch(Exception e){failed++;}}
            final int bad=failed;
            runOnUiThread(()->{
                busy=false;
                for(Library.Item it:added)Library.commit(app,it);
                String msg=null;
                if(!added.isEmpty()){
                    try{Library.activate(app,added.get(0));}
                    catch(Exception e){msg="Added, but the first item could not be opened.";}
                }
                if(bad>0)msg=bad+(bad==1?" file":" files")+" could not be read. Try JPEG, PNG or MP4.";
                if(!isDestroyed())refresh(msg);
            });
        }).start();
    }
}
