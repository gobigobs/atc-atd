package com.atticafe.attendance;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Typeface;
import android.hardware.Camera;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.Surface;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.TextView;

import java.io.File;
import java.io.FileOutputStream;
import java.util.UUID;

/** Opens the front camera inside the app, counts 3-2-1, takes the selfie, saves the punch. */
@SuppressWarnings("deprecation") // old Camera API: no extra libraries needed, works on every phone
public class CaptureActivity extends Activity implements SurfaceHolder.Callback {

    private final Handler handler = new Handler(Looper.getMainLooper());
    private Camera camera;
    private int camId = -1, camOrientation = 270;
    private TextView big, label;
    private String name;
    private boolean done = false;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        name = getIntent().getStringExtra("name");

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        SurfaceView sv = new SurfaceView(this);
        sv.getHolder().addCallback(this);
        root.addView(sv);

        label = new TextView(this);
        label.setText(name + " — camera-va paarunga");
        label.setTextSize(22);
        label.setTextColor(Color.WHITE);
        label.setBackgroundColor(0x99000000);
        label.setGravity(Gravity.CENTER);
        label.setPadding(20, 30, 20, 30);
        root.addView(label, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP));

        big = new TextView(this);
        big.setTextSize(110);
        big.setTypeface(Typeface.DEFAULT_BOLD);
        big.setTextColor(Color.WHITE);
        big.setShadowLayer(12, 0, 0, Color.BLACK);
        big.setGravity(Gravity.CENTER);
        root.addView(big, new FrameLayout.LayoutParams(-1, -1));

        setContentView(root);

        // Safety net: if the camera never answers, save the punch without a photo after 12 s
        handler.postDelayed(() -> { if (!done) save(null); }, 12000);
    }

    @Override public void onBackPressed() { /* blocked */ }

    @Override
    public void surfaceCreated(SurfaceHolder h) {
        try {
            Camera.CameraInfo info = new Camera.CameraInfo();
            for (int i = 0; i < Camera.getNumberOfCameras(); i++) {
                Camera.getCameraInfo(i, info);
                if (info.facing == Camera.CameraInfo.CAMERA_FACING_FRONT) { camId = i; camOrientation = info.orientation; break; }
            }
            if (camId < 0) camId = 0;
            camera = Camera.open(camId);
            camera.setDisplayOrientation(displayRotation());
            Camera.Parameters p = camera.getParameters();
            Camera.Size best = null;
            for (Camera.Size s : p.getSupportedPictureSizes()) {
                // pick a small picture (~640 px) to keep the upload light
                if (s.width >= 640 && (best == null || s.width < best.width)) best = s;
            }
            if (best != null) p.setPictureSize(best.width, best.height);
            camera.setParameters(p);
            camera.setPreviewDisplay(h);
            camera.startPreview();
            countdown(3);
        } catch (Exception e) {
            save(null); // camera busy/broken: still record the punch, flagged NO PHOTO
        }
    }

    private int displayRotation() {
        int rot = getWindowManager().getDefaultDisplay().getRotation();
        int deg = rot == Surface.ROTATION_90 ? 90 : rot == Surface.ROTATION_180 ? 180 : rot == Surface.ROTATION_270 ? 270 : 0;
        int r = (camOrientation + deg) % 360;
        return (360 - r) % 360; // front camera is mirrored
    }

    private void countdown(int n) {
        if (done) return;
        if (n == 0) {
            big.setText("📸");
            try {
                camera.takePicture(null, null, (data, cam) -> new Thread(() -> save(data)).start());
            } catch (Exception e) {
                save(null);
            }
            return;
        }
        big.setText(String.valueOf(n));
        handler.postDelayed(() -> countdown(n - 1), 1000);
    }

    private synchronized void save(byte[] jpeg) {
        if (done) return;
        done = true;
        Store s = Store.get(this);

        Store.Punch p = new Store.Punch();
        p.id = UUID.randomUUID().toString();
        p.name = name;
        p.time = System.currentTimeMillis();
        Store.Punch last = s.lastToday(name);
        p.type = (last == null || "OUT".equals(last.type)) ? "IN" : "OUT";

        String warn = s.timeWarning();
        if (jpeg != null) {
            p.photoPath = savePhoto(jpeg, p.id);
        }
        if (p.photoPath == null) warn = warn.isEmpty() ? "NO PHOTO" : warn + " + NO PHOTO";
        p.warning = warn;
        s.addPunch(p);

        Sync.runInBackground(this, null);
        runOnUiThread(() -> showDone(p));
    }

    private String savePhoto(byte[] jpeg, String id) {
        try {
            Bitmap bmp = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.length);
            Matrix m = new Matrix();
            m.postRotate(camOrientation);      // make it upright
            m.postScale(-1, 1);                // un-mirror the selfie
            float scale = 640f / Math.max(bmp.getWidth(), bmp.getHeight());
            if (scale < 1) m.postScale(scale, scale);
            Bitmap out = Bitmap.createBitmap(bmp, 0, 0, bmp.getWidth(), bmp.getHeight(), m, true);
            File dir = new File(getFilesDir(), "photos"); // app-private, not in the gallery
            if (!dir.exists()) dir.mkdirs();
            File f = new File(dir, id + ".jpg");
            try (FileOutputStream fos = new FileOutputStream(f)) {
                out.compress(Bitmap.CompressFormat.JPEG, 70, fos);
            }
            return f.getAbsolutePath();
        } catch (Exception e) {
            return null;
        }
    }

    private void showDone(Store.Punch p) {
        releaseCamera();
        boolean in = "IN".equals(p.type);
        big.setTextSize(34);
        big.setText((in ? "✅ " : "👋 ") + p.name + "\n" + p.type + " — " + Store.fmt(p.time, "hh:mm a"));
        big.setBackgroundColor(in ? Color.parseColor("#2A9D8F") : Color.parseColor("#E76F51"));
        label.setText(in ? "Welcome! 🙏" : "Bye! See you tomorrow");
        handler.postDelayed(this::finish, 3000);
    }

    private void releaseCamera() {
        if (camera != null) {
            try { camera.stopPreview(); camera.release(); } catch (Exception ignored) { }
            camera = null;
        }
    }

    @Override public void surfaceChanged(SurfaceHolder h, int f, int w, int ht) { }
    @Override public void surfaceDestroyed(SurfaceHolder h) { releaseCamera(); }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        releaseCamera();
        super.onDestroy();
    }
}
