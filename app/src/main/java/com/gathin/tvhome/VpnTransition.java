package com.gathin.tvhome;

import android.accessibilityservice.AccessibilityService;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.PixelFormat;
import android.view.View;
import android.view.WindowManager;
import android.widget.ImageView;

/** Short-lived continuity frame, drawn exclusively from Astralume's own view tree. */
final class VpnTransition {
    private final WindowManager windows;
    private ImageView frame;

    VpnTransition(AccessibilityService service, View home) {
        windows = service.getSystemService(WindowManager.class);
        int w = home.getWidth(), h = home.getHeight();
        if (w <= 0 || h <= 0 || !home.hasWindowFocus()) return;
        float scale = Math.min(1f, 1920f / w);
        Bitmap picture = Bitmap.createBitmap(Math.round(w * scale), Math.round(h * scale), Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(picture);
        canvas.scale(scale, scale);
        home.draw(canvas);
        ImageView image = new ImageView(service);
        image.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        image.setScaleType(ImageView.ScaleType.FIT_XY);
        image.setImageBitmap(picture);
        WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                -1, -1, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_FULLSCREEN,
                PixelFormat.OPAQUE);
        params.windowAnimations = 0;
        params.setTitle("Astralume · AmneziaVPN");
        windows.addView(image, params);
        frame = image;
    }

    boolean ready() { return frame != null; }

    void close() {
        if (frame == null) return;
        try { windows.removeViewImmediate(frame); } catch (IllegalArgumentException ignored) {}
        frame = null;
    }
}
