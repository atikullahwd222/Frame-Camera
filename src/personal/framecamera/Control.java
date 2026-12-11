package personal.framecamera;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.widget.Toast;

/**
 * Scriptable control for automated testing. Runs on the app main thread.
 * Example: adb shell am broadcast -n personal.framecamera/.Control -e cmd next
 */
public class Control extends BroadcastReceiver {
    public void onReceive(Context c, Intent intent) {
        String cmd = intent.getStringExtra("cmd");
        if (cmd == null) return;
        Frames.load(c); Library.load(c);
        try {
            switch (cmd) {
                case "next": Library.step(c, 1); break;
                case "prev": Library.step(c, -1); break;
                case "select": {
                    int i = intent.getIntExtra("index", -1);
                    if (i >= 0 && i < Library.items.size()) Library.activate(c, Library.items.get(i));
                    break;
                }
                case "feed_on": setFeed(c, true); break;
                case "feed_off": setFeed(c, false); break;
                case "portrait": Frames.portrait = true; Frames.publish(c); break;
                case "landscape": Frames.portrait = false; Frames.publish(c); break;
                case "play": Clip.play(); break;
                case "pause": Clip.pause(); break;
                case "restart": Clip.restart(); break;
                case "reset": Frames.reset(); Frames.publish(c); Library.remember(c); break;
                case "stamp_on": Frames.stamp = true; Frames.publish(c); break;
                case "stamp_off": Frames.stamp = false; Frames.publish(c); break;
                default:
                    Toast.makeText(c, "Unknown cmd: " + cmd, Toast.LENGTH_SHORT).show();
                    return;
            }
            Bubble.refresh();
        } catch (Exception e) {
            android.util.Log.e("FrameCamera", "Control failed: " + cmd, e);
        }
    }

    private void setFeed(Context c, boolean on) {
        if (Frames.enabled == on) return;
        Frames.toggleFeed(c);
    }
}
