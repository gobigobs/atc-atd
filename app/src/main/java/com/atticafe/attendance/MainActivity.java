package com.atticafe.attendance;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.UserManager;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/** Main kiosk screen: clock + one big button per staff member. */
public class MainActivity extends Activity {

    static final int BG = Color.parseColor("#1B1B1F");
    static final int ACCENT = Color.parseColor("#F4A261");

    private final Handler handler = new Handler(Looper.getMainLooper());
    private TextView clock, date, pending;
    private LinearLayout buttons;

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            long now = System.currentTimeMillis();
            clock.setText(Store.fmt(now, "hh:mm:ss a"));
            date.setText(Store.fmt(now, "EEEE, dd MMM yyyy"));
            handler.postDelayed(this, 1000);
        }
    };

    private final Runnable syncLoop = new Runnable() {
        @Override public void run() {
            Sync.runInBackground(MainActivity.this, (n, e) -> runOnUiThread(MainActivity.this::refreshPending));
            handler.postDelayed(this, 5 * 60 * 1000L); // every 5 minutes
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(BG);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(24), dp(40), dp(24), dp(24));

        TextView title = text("ATTI CAFE", 20, ACCENT, true);
        title.setLetterSpacing(0.2f);
        col.addView(title);

        clock = text("", 52, Color.WHITE, true);
        col.addView(clock);
        date = text("", 18, Color.LTGRAY, false);
        col.addView(date);

        TextView hint = text("Unga peru-va tap pannunga 👇", 18, Color.LTGRAY, false);
        hint.setPadding(0, dp(28), 0, dp(12));
        col.addView(hint);

        ScrollView sv = new ScrollView(this);
        buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.VERTICAL);
        sv.addView(buttons);
        col.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));

        pending = text("", 13, Color.GRAY, false);
        col.addView(pending);

        root.addView(col);

        // Small lock in the corner: long-press opens the admin PIN prompt
        TextView lock = text("🔒", 22, Color.GRAY, false);
        lock.setPadding(dp(16), dp(16), dp(16), dp(16));
        lock.setOnLongClickListener(v -> { askPin(); return true; });
        root.addView(lock, new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.END));

        setContentView(root);

        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.CAMERA}, 1);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        buildButtons();
        refreshPending();
        handler.post(tick);
        handler.post(syncLoop);
        Kiosk.enter(this);
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(tick);
        handler.removeCallbacks(syncLoop);
    }

    @Override
    public void onBackPressed() { /* blocked */ }

    private void buildButtons() {
        buttons.removeAllViews();
        for (String name : Store.get(this).staff()) {
            Button btn = new Button(this);
            btn.setText(name);
            btn.setAllCaps(false);
            btn.setTextSize(30);
            btn.setTypeface(Typeface.DEFAULT_BOLD);
            btn.setTextColor(Color.parseColor("#1B1B1F"));
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(ACCENT);
            bg.setCornerRadius(dp(20));
            btn.setBackground(bg);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(110));
            lp.bottomMargin = dp(16);
            btn.setOnClickListener(v -> punch(name));
            buttons.addView(btn, lp);
        }
    }

    private void punch(String name) {
        Store.Punch last = Store.get(this).lastToday(name);
        if (last != null && System.currentTimeMillis() - last.time < 2 * 60 * 1000L) {
            Toast.makeText(this, name + " ippo dhaan punch pannirukeenga ✋", Toast.LENGTH_LONG).show();
            return;
        }
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.CAMERA}, 1);
            return;
        }
        startActivity(new Intent(this, CaptureActivity.class).putExtra("name", name));
    }

    private void refreshPending() {
        int n = Store.get(this).unsyncedCount();
        pending.setText(n == 0 ? "✓ All synced to Google Sheet" : "⏳ " + n + " punch(es) waiting for internet");
    }

    private void askPin() {
        EditText in = new EditText(this);
        in.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        in.setHint("Admin PIN");
        new AlertDialog.Builder(this)
                .setTitle("Admin")
                .setView(in)
                .setPositiveButton("Open", (d, w) -> {
                    if (in.getText().toString().equals(Store.get(this).pin())) {
                        startActivity(new Intent(this, AdminActivity.class));
                    } else {
                        Toast.makeText(this, "Wrong PIN", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    TextView text(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }

    /** Optional strong lock. Works only if the app was made Device Owner once (see README). */
    static class Kiosk {
        static void enter(Activity a) {
            DevicePolicyManager dpm = (DevicePolicyManager) a.getSystemService(Context.DEVICE_POLICY_SERVICE);
            if (dpm == null || !dpm.isDeviceOwnerApp(a.getPackageName())) return;
            if (Store.get(a).prefs().getBoolean("kioskOff", false)) return;
            ComponentName admin = new ComponentName(a, AdminReceiver.class);
            try {
                dpm.setLockTaskPackages(admin, new String[]{a.getPackageName()});
                dpm.setAutoTimeRequired(admin, true);
                dpm.addUserRestriction(admin, UserManager.DISALLOW_CONFIG_DATE_TIME);
                dpm.addUserRestriction(admin, UserManager.DISALLOW_FACTORY_RESET);
                dpm.addUserRestriction(admin, UserManager.DISALLOW_SAFE_BOOT);
                dpm.addUserRestriction(admin, UserManager.DISALLOW_ADD_USER);
                dpm.setStatusBarDisabled(admin, true);
                a.startLockTask();
            } catch (Exception ignored) { }
        }

        static void exit(Activity a) {
            Store.get(a).prefs().edit().putBoolean("kioskOff", true).apply();
            DevicePolicyManager dpm = (DevicePolicyManager) a.getSystemService(Context.DEVICE_POLICY_SERVICE);
            try {
                if (dpm != null && dpm.isDeviceOwnerApp(a.getPackageName())) {
                    ComponentName admin = new ComponentName(a, AdminReceiver.class);
                    dpm.setStatusBarDisabled(admin, false);
                    dpm.clearUserRestriction(admin, UserManager.DISALLOW_CONFIG_DATE_TIME);
                }
                a.stopLockTask();
            } catch (Exception ignored) { }
        }
    }
}
