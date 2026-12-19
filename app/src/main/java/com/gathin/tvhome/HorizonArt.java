package com.gathin.tvhome;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Paint;
import java.io.FileOutputStream;
import java.io.IOException;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.widget.ImageView;
import java.io.File;
import java.lang.ref.WeakReference;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;

/** Shares the same small artwork between the grid and library. Views never own decode jobs. */
final class HorizonArt {
    private HorizonArt() {}
    private static final ExecutorService WORK = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final LruCache<String, Bitmap> CACHE = new LruCache<>(3 * 1024 * 1024) {
        @Override protected int sizeOf(String key, Bitmap b) { return b.getAllocationByteCount(); }
    };
    private static volatile int generation;

    static void clear() {
        generation++;
        CACHE.evictAll();
    }

    static void bind(ImageView target, String pkg) {
        target.setTag(pkg);
        Bitmap hit = CACHE.get(pkg);
        target.setImageBitmap(hit);
        if (hit != null) return;
        final int epoch = generation;
        Context app = target.getContext().getApplicationContext();
        WeakReference<ImageView> ref = new WeakReference<>(target);
        WORK.execute(() -> {
            if (epoch != generation) return;
            Bitmap cached = CACHE.get(pkg);
            if (cached == null) {
                try {
                    cached = read(app, pkg);
                    if (cached == null) cached = adapt(app, pkg);
                } catch (Exception | OutOfMemoryError unavailable) {
                    // The package may have disappeared between querying and binding.
                }
                if (cached != null && epoch == generation) CACHE.put(pkg, cached);
            }
            Bitmap result = cached;
            MAIN.post(() -> {
                ImageView v = ref.get();
                if (v == null || epoch != generation || !pkg.equals(v.getTag())) return;
                if (result != null) v.setImageBitmap(result);
                else v.setImageResource(R.drawable.ic_apps);
            });
        });
    }

    private static Bitmap read(Context context, String pkg) {
        File base = Config.dir(context);
        if (base == null) return null;
        File f = new File(new File(base, "horizon"), pkg + ".webp");
        if (!f.isFile() || f.length() > 256 * 1024) return null;
        return decode(f);
    }

    private static Bitmap decode(File f) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(f.getPath(), o);
        if (o.outWidth != 320 || o.outHeight != 180) return null;
        o.inJustDecodeBounds = false;
        return BitmapFactory.decodeFile(f.getPath(), o);
    }

    // A manual 320×180 WebP always wins. A changed package gets a new cache key,
    // even if Android installed it while HOME was stopped.
    static void prepare(Context context, String pkg) {
        if (pkg == null || !pkg.matches("[a-zA-Z0-9_.]+")) return;
        Context app = context.getApplicationContext();
        WORK.execute(() -> {
            File base = Config.dir(app);
            if (base != null && new File(base, "horizon/" + pkg + ".webp").isFile()) return;
            try { adapt(app, pkg); }
            catch (Exception | OutOfMemoryError ignored) { /* First bind can retry. */ }
        });
    }

    private static Bitmap adapt(Context context, String pkg) throws Exception {
        long updated = context.getPackageManager().getPackageInfo(pkg,0).lastUpdateTime;
        File dir = new File(context.getCacheDir(), "horizon-icons-v1");
        File file = new File(dir, pkg + "-" + updated + ".png");
        if (file.isFile() && file.length() <= 256 * 1024) {
            Bitmap hit = decode(file);
            if (hit != null) return hit;
        }
        Drawable mark = context.getPackageManager().getApplicationIcon(pkg).mutate();
        final int size = 256;
        Bitmap sample = Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888);
        int w = Math.max(1,mark.getIntrinsicWidth()), h = Math.max(1,mark.getIntrinsicHeight());
        float scale = (float) size / Math.max(w,h);
        mark.setBounds(0,0,Math.max(1, Math.round(w*scale)),Math.max(1, Math.round(h*scale)));
        mark.draw(new Canvas(sample));
        int[] pixels = new int[size*size];
        sample.getPixels(pixels,0,size,0,0,size,size);
        IconFit fit = new IconFit(pixels,size);
        Bitmap tile = Bitmap.createBitmap(320,180,Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(tile);
        canvas.drawColor(fit.surface);
        Rect src = new Rect(fit.left,fit.top,fit.right,fit.bottom);
        float hw = src.width()*fit.scale/2, hh = src.height()*fit.scale/2;
        canvas.drawBitmap(sample,src,new RectF(fit.x-hw, fit.y-hh, fit.x+hw, fit.y+hh),
                new Paint(Paint.FILTER_BITMAP_FLAG));
        sample.recycle();
        if (dir.isDirectory() || dir.mkdirs()) {
            try {
                File tmp = File.createTempFile("tile-", ".tmp", dir);
                try {
                    try (FileOutputStream stream = new FileOutputStream(tmp)) {
                        if (!tile.compress(Bitmap.CompressFormat.PNG,100,stream)) return tile;
                    }
                    if (tmp.renameTo(file)) {
                        File[] files = dir.listFiles();
                        if (files != null) {
                            java.util.Arrays.sort(files, (a,b) -> Long.compare(b.lastModified(),a.lastModified()));
                            long bytes = 0;
                            for (File f : files) {
                                if (!f.equals(file) && f.getName().startsWith(pkg+"-")) f.delete();
                                else if ((bytes += f.length()) > 4*1024*1024) f.delete();
                            }
                        }
                    }
                } finally { if (tmp.exists()) tmp.delete(); }
            } catch (IOException ignored) { /* The memory cache still works on a full disk. */ }
        }
        return tile;
    }
}
