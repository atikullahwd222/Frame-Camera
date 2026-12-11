package personal.framecamera;

import android.content.Context;
import android.content.Intent;
import android.graphics.*;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import java.io.*;
import java.util.*;
import org.json.*;

/**
 * Saved photos and videos the camera can switch between. Each item keeps its own framing.
 * Photos are stored as a downscaled copy in files/media/ (no lasting URI grant needed);
 * videos keep a persistable read grant on their document URI. Thumbnails live in files/thumbs/.
 * The list and the active item are kept in the "library" preferences as JSON.
 */
final class Library {
    static final class Item {
        String id; boolean video; String uri;
        float zoom = 1, x, y; int angle;
        boolean flip; int fit;                       // mirror, fit mode (0 auto/1 fill/2 fit)
        float bright, contrast = 1, sat = 1;         // image adjustments
        boolean fav; String label;                   // star and optional name
        final List<Integer> marks = new ArrayList<>(); // saved jump points, ms, ascending
    }

    static final List<Item> items = new ArrayList<>();
    static String current;
    private static boolean loaded;
    private static final Map<String, Bitmap> thumbs = Collections.synchronizedMap(new HashMap<>());
    private static final int THUMB = 160;

    private Library() {}

    static File dir(Context c, String name) { File d = new File(c.getFilesDir(), name); d.mkdirs(); return d; }
    static File mediaFile(Context c, Item it) { return new File(dir(c, "media"), it.id + ".jpg"); }
    static File thumbFile(Context c, Item it) { return new File(dir(c, "thumbs"), it.id + ".jpg"); }

    // ---- persistence ----

    static void load(Context c) {
        if (loaded) return;
        loaded = true;
        try {
            String raw = c.getSharedPreferences("library", 0).getString("json", null);
            if (raw != null) {
                JSONObject o = new JSONObject(raw);
                current = o.optString("current", null);
                JSONArray a = o.getJSONArray("items");
                for (int i = 0; i < a.length(); i++) {
                    JSONObject j = a.getJSONObject(i);
                    Item it = new Item();
                    it.id = j.getString("id"); it.video = j.getBoolean("video"); it.uri = j.optString("uri", null);
                    it.zoom = (float) j.optDouble("zoom", 1); it.x = (float) j.optDouble("x", 0);
                    it.y = (float) j.optDouble("y", 0); it.angle = j.optInt("angle", 0);
                    it.flip = j.optBoolean("flip", false); it.fit = j.optInt("fit", 0);
                    it.bright = (float) j.optDouble("bright", 0); it.contrast = (float) j.optDouble("contrast", 1);
                    it.sat = (float) j.optDouble("sat", 1);
                    it.fav = j.optBoolean("fav", false); it.label = j.has("label") ? j.optString("label", null) : null;
                    JSONArray m = j.optJSONArray("marks");
                    if (m != null) for (int k = 0; k < m.length(); k++) it.marks.add(m.getInt(k));
                    items.add(it);
                }
            }
        } catch (JSONException e) { items.clear(); current = null; }
        if (items.isEmpty()) migrate(c);
    }

    static void save(Context c) {
        try {
            JSONArray a = new JSONArray();
            for (Item it : items) {
                JSONObject j = new JSONObject().put("id", it.id).put("video", it.video)
                    .put("zoom", it.zoom).put("x", it.x).put("y", it.y).put("angle", it.angle)
                    .put("flip", it.flip).put("fit", it.fit)
                    .put("bright", it.bright).put("contrast", it.contrast).put("sat", it.sat)
                    .put("fav", it.fav);
                if (it.uri != null) j.put("uri", it.uri);
                if (it.label != null) j.put("label", it.label);
                if (!it.marks.isEmpty()) j.put("marks", new JSONArray(it.marks));
                a.put(j);
            }
            JSONObject o = new JSONObject().put("items", a);
            if (current != null) o.put("current", current);
            c.getSharedPreferences("library", 0).edit().putString("json", o.toString()).apply();
        } catch (JSONException e) { android.util.Log.e("FrameCamera", "Cannot save library", e); }
    }

    /** Brings a single selection from earlier builds into the library. */
    private static void migrate(Context c) {
        String clip = c.getSharedPreferences("clip", 0).getString("uri", null);
        File still = new File(c.getFilesDir(), "source.jpg");
        Item it = new Item();
        it.id = newId();
        try {
            if (clip != null) {
                it.video = true; it.uri = clip;
                Bitmap first = Frames.source;
                if (first == null) first = videoFrame(c, Uri.parse(clip));
                writeThumb(c, it, first);
            } else if (still.exists()) {
                copy(still, mediaFile(c, it));
                writeThumb(c, it, BitmapFactory.decodeFile(still.getPath()));
            } else return;
        } catch (Exception e) { return; }
        it.zoom = Frames.zoom; it.x = Frames.x; it.y = Frames.y; it.angle = Frames.angle;
        items.add(it); current = it.id; save(c);
    }

    // ---- queries ----

    static Item current() { for (Item it : items) if (it.id.equals(current)) return it; return null; }
    static int currentIndex() { for (int i = 0; i < items.size(); i++) if (items.get(i).id.equals(current)) return i; return -1; }

    // ---- jump points (marks) on the active video ----

    static List<Integer> marks() {
        Item it = current();
        return it != null && it.video ? it.marks : java.util.Collections.<Integer>emptyList();
    }

    /** Pins ms on the active video, ignoring one within 300 ms of an existing point. Returns false if it was a near-duplicate. */
    static boolean addMark(Context c, long ms) {
        Item it = current();
        if (it == null || !it.video) return false;
        int m = (int) Math.max(0, ms);
        for (int existing : it.marks) if (Math.abs(existing - m) < 300) return false;
        it.marks.add(m);
        java.util.Collections.sort(it.marks);
        save(c);
        return true;
    }

    static void removeMark(Context c, int ms) {
        Item it = current();
        if (it != null && it.marks.remove((Integer) ms)) save(c);
    }

    static Bitmap thumb(Context c, Item it) {
        Bitmap b = thumbs.get(it.id);
        if (b == null) { b = BitmapFactory.decodeFile(thumbFile(c, it).getPath()); if (b != null) thumbs.put(it.id, b); }
        return b;
    }

    // ---- adding (prepare off the main thread, then commit on it) ----

    /** Copies or validates the media and writes its thumbnail. Safe to call on a worker thread. */
    static Item prepare(Context c, Uri uri) throws IOException {
        String type = c.getContentResolver().getType(uri);
        Item it = new Item();
        it.id = newId();
        if (type != null && type.startsWith("video/")) {
            it.video = true; it.uri = uri.toString();
            // Document-picker URIs can be kept across restarts; a shared URI may only grant
            // read for this session. Take the lasting grant when offered, else carry on.
            try { c.getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION); }
            catch (SecurityException ignored) {}
            Bitmap first = videoFrame(c, uri);
            if (first == null) throw new IOException("Unreadable video");
            writeThumb(c, it, first);
        } else {
            Bitmap b = ImageDecoder.decodeBitmap(ImageDecoder.createSource(c.getContentResolver(), uri), (d, info, s) -> {
                int w = info.getSize().getWidth(), h = info.getSize().getHeight();
                double ratio = Math.min(1, 2048.0 / Math.max(w, h));
                d.setTargetSize(Math.max(1, (int) (w * ratio)), Math.max(1, (int) (h * ratio)));
                d.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
            });
            File out = mediaFile(c, it);
            try (FileOutputStream f = new FileOutputStream(out)) {
                if (!b.compress(Bitmap.CompressFormat.JPEG, 95, f)) throw new IOException("Cannot store photo");
            }
            writeThumb(c, it, b);
            b.recycle();
        }
        return it;
    }

    static void commit(Context c, Item it) { items.add(it); save(c); }

    /** Adds a generated test pattern as a photo item and returns it. */
    static Item addPattern(Context c, int type) throws IOException {
        Bitmap b = Patterns.make(type);
        Item it = new Item(); it.id = newId(); it.label = Patterns.NAMES[type];
        try (FileOutputStream f = new FileOutputStream(mediaFile(c, it))) {
            if (!b.compress(Bitmap.CompressFormat.JPEG, 92, f)) throw new IOException("Cannot store pattern");
        }
        writeThumb(c, it, b);
        b.recycle();
        items.add(it); save(c);
        return it;
    }

    // ---- switching ----

    /** Stores the live framing and adjustments on the active item. */
    static void remember(Context c) {
        Item cur = current();
        if (cur == null) return;
        cur.zoom = Frames.zoom; cur.x = Frames.x; cur.y = Frames.y; cur.angle = Frames.angle;
        cur.flip = Frames.flip; cur.fit = Frames.fit;
        cur.bright = Frames.bright; cur.contrast = Frames.contrast; cur.sat = Frames.sat;
        save(c);
    }

    private static void applyFraming(Item it) {
        Frames.zoom = it.zoom; Frames.x = it.x; Frames.y = it.y; Frames.angle = it.angle;
        Frames.flip = it.flip; Frames.fit = it.fit;
        Frames.bright = it.bright; Frames.contrast = it.contrast; Frames.sat = it.sat;
    }

    /** Makes the item the camera source, restoring its framing. Main thread only. */
    static void activate(Context c, Item it) throws IOException {
        if (it.id.equals(current) && Frames.source != null) return;
        remember(c);
        Item prev = current();
        applyFraming(it);
        try {
            if (it.video) {
                Clip.open(c, Uri.parse(it.uri), true);
                Frames.resumeClip = !Frames.enabled;
            } else {
                Bitmap b = BitmapFactory.decodeFile(mediaFile(c, it).getPath());
                if (b == null) throw new IOException("Photo is missing");
                Clip.clear(c);
                Frames.resumeClip = false;
                Frames.write(c, "source.jpg", out -> { if (!b.compress(Bitmap.CompressFormat.JPEG, 95, out)) throw new IOException(); });
                Frames.source = b;
                Frames.publish(c);
            }
        } catch (IOException e) {
            if (prev != null) applyFraming(prev);
            throw e;
        }
        current = it.id;
        save(c);
    }

    /** Steps through the list, wrapping at either end. */
    static void step(Context c, int delta) throws IOException {
        if (items.isEmpty()) return;
        int i = currentIndex();
        int n = items.size();
        activate(c, items.get(((i < 0 ? 0 : i) + delta + n) % n));
    }

    static void remove(Context c, Item it) {
        int index = items.indexOf(it);
        if (index < 0) return;
        boolean wasCurrent = it.id.equals(current);
        items.remove(index);
        thumbs.remove(it.id);
        mediaFile(c, it).delete();
        thumbFile(c, it).delete();
        if (it.video && it.uri != null) {
            try { c.getContentResolver().releasePersistableUriPermission(Uri.parse(it.uri), Intent.FLAG_GRANT_READ_URI_PERMISSION); }
            catch (SecurityException ignored) {}
        }
        if (wasCurrent) {
            current = null;
            boolean switched = false;
            for (int k = 0; k < items.size() && !switched; k++) {
                Item next = items.get((Math.min(index, items.size() - 1) + k) % items.size());
                try { activate(c, next); switched = true; } catch (IOException ignored) {}
            }
            if (!switched) { Clip.clear(c); Frames.clear(c); }
        }
        save(c);
    }

    // ---- item management ----

    static void toggleFav(Context c, Item it) { it.fav = !it.fav; save(c); }
    static void setLabel(Context c, Item it, String label) {
        label = label == null ? null : label.trim();
        it.label = (label == null || label.isEmpty()) ? null : label;
        save(c);
    }
    /** A name to show: the label, else a type + number fallback. */
    static String name(Item it) {
        if (it.label != null) return it.label;
        int n = 1; for (Item o : items) { if (o == it) break; if (o.video == it.video) n++; }
        return (it.video ? "Video " : "Photo ") + n;
    }
    /** Moves an item within the list by delta, clamped. */
    static void move(Context c, Item it, int delta) {
        int i = items.indexOf(it); if (i < 0) return;
        int j = Math.max(0, Math.min(items.size() - 1, i + delta));
        if (i == j) return;
        items.remove(i); items.add(j, it); save(c);
    }
    /** Copies an item (new id, same media and framing) and inserts it after the original. */
    static Item duplicate(Context c, Item it) throws IOException {
        Item copy = new Item();
        copy.id = newId(); copy.video = it.video; copy.uri = it.uri;
        copy.zoom = it.zoom; copy.x = it.x; copy.y = it.y; copy.angle = it.angle;
        copy.flip = it.flip; copy.fit = it.fit;
        copy.bright = it.bright; copy.contrast = it.contrast; copy.sat = it.sat;
        copy.label = it.label == null ? null : it.label + " copy";
        copy.marks.addAll(it.marks);
        if (!it.video) copy(mediaFile(c, it), mediaFile(c, copy));
        copy(thumbFile(c, it), thumbFile(c, copy));
        int at = items.indexOf(it);
        items.add(at < 0 ? items.size() : at + 1, copy);
        save(c);
        return copy;
    }

    // ---- helpers ----

    private static String newId() { return Long.toString(System.currentTimeMillis(), 36) + Integer.toString(new Random().nextInt(1 << 20), 36); }

    static Bitmap videoFrame(Context c, Uri uri) {
        MediaMetadataRetriever r = new MediaMetadataRetriever();
        try { r.setDataSource(c, uri); return r.getScaledFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 640, 640); }
        catch (RuntimeException e) { return null; }
        finally { try { r.release(); } catch (IOException ignored) {} }
    }

    private static void writeThumb(Context c, Item it, Bitmap src) throws IOException {
        if (src == null) throw new IOException("No preview");
        int side = Math.min(src.getWidth(), src.getHeight());
        Bitmap t = Bitmap.createBitmap(THUMB, THUMB, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(t);
        Rect from = new Rect((src.getWidth() - side) / 2, (src.getHeight() - side) / 2, (src.getWidth() + side) / 2, (src.getHeight() + side) / 2);
        cv.drawBitmap(src, from, new Rect(0, 0, THUMB, THUMB), new Paint(Paint.FILTER_BITMAP_FLAG));
        try (FileOutputStream f = new FileOutputStream(thumbFile(c, it))) { t.compress(Bitmap.CompressFormat.JPEG, 88, f); }
        thumbs.put(it.id, t);
    }

    private static void copy(File from, File to) throws IOException {
        try (InputStream in = new FileInputStream(from); OutputStream out = new FileOutputStream(to)) {
            byte[] buf = new byte[65536]; int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        }
    }
}
