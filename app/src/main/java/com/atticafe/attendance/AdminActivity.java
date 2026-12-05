package com.atticafe.attendance;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/** Owner-only screen, opened with the Admin PIN. */
public class AdminActivity extends Activity {

    private LinearLayout col;
    private Store s;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        s = Store.get(this);
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(Color.WHITE);
        col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(20), dp(24), dp(20), dp(40));
        sv.addView(col);
        setContentView(sv);
        build();
    }

    private void build() {
        col.removeAllViews();

        header("⚙️ Admin");
        Button back = button("← Back to attendance screen", v -> finish());
        col.addView(back);

        // ---- sync ----
        header("Google Sheet sync");
        int pending = s.unsyncedCount();
        note(pending == 0 ? "✓ Ellaa punch-um Sheet-ku poyiduchu" : "⏳ " + pending + " punch innum anuppala");
        col.addView(button("Sync now", v -> {
            Toast.makeText(this, "Sending…", Toast.LENGTH_SHORT).show();
            Sync.runInBackground(this, (n, err) -> runOnUiThread(() -> {
                Toast.makeText(this, err == null ? "Sent " + n + " ✓" : "Sent " + n + ". Problem: " + err,
                        Toast.LENGTH_LONG).show();
                build();
            }));
        }));

        // ---- today ----
        header("Indha naal punches");
        java.util.List<Store.Punch> today = s.today();
        if (today.isEmpty()) note("Innum yaarum punch pannala");
        for (Store.Punch p : today) col.addView(punchRow(p));

        // ---- staff ----
        header("Staff");
        for (String name : s.staff()) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            TextView t = new TextView(this);
            t.setText(name);
            t.setTextSize(18);
            t.setTextColor(Color.BLACK);
            row.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
            Button del = new Button(this);
            del.setText("Remove");
            del.setOnClickListener(v -> confirm("Remove " + name + "?", () -> { s.removeStaff(name); build(); }));
            row.addView(del);
            col.addView(row);
        }
        EditText newName = field("Pudhu staff name", "", false);
        col.addView(button("+ Add staff", v -> {
            String n = newName.getText().toString().trim();
            if (!n.isEmpty()) { s.addStaff(n); build(); }
        }));

        // ---- connection ----
        header("Google Sheet link");
        EditText url = field("Apps Script Web App URL (https://script.google.com/...)", s.scriptUrl(), false);
        EditText key = field("Secret key (script-la potta adhey key)", s.secretKey(), false);
        col.addView(button("Save link", v -> {
            String u = url.getText().toString().trim();
            if (!u.isEmpty() && !u.startsWith("https://script.google.com/")) {
                Toast.makeText(this, "Link https://script.google.com/ -la start aaganum", Toast.LENGTH_LONG).show();
                return;
            }
            s.prefs().edit().putString("url", u).putString("key", key.getText().toString().trim()).apply();
            Toast.makeText(this, "Saved ✓", Toast.LENGTH_SHORT).show();
        }));

        // ---- PIN ----
        header("Admin PIN");
        EditText pin = field("Pudhu 4-digit PIN", "", true);
        col.addView(button("Change PIN", v -> {
            String p = pin.getText().toString().trim();
            if (p.length() < 4) { Toast.makeText(this, "Minimum 4 digit", Toast.LENGTH_SHORT).show(); return; }
            s.prefs().edit().putString("pin", p).apply();
            Toast.makeText(this, "PIN changed ✓", Toast.LENGTH_SHORT).show();
            pin.setText("");
        }));

        // ---- kiosk ----
        header("Lock");
        boolean off = s.prefs().getBoolean("kioskOff", false);
        note(off ? "Strong lock OFF" : "Strong lock ON (Device Owner setup pannirundhaa mattum)");
        if (off) {
            col.addView(button("Lock ON pannu", v -> {
                s.prefs().edit().putBoolean("kioskOff", false).apply();
                finish();
            }));
        } else {
            col.addView(button("Lock OFF pannu (phone-ah normal-ah use panna)", v ->
                    confirm("Lock off pannalaamaa?", () -> { MainActivity.Kiosk.exit(this); build(); })));
        }
    }

    private View punchRow(Store.Punch p) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(6), 0, dp(6));
        ImageView img = new ImageView(this);
        if (p.photoPath != null) {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inSampleSize = 4;
            Bitmap bm = BitmapFactory.decodeFile(p.photoPath, o);
            if (bm != null) img.setImageBitmap(bm);
            img.setOnClickListener(v -> showPhoto(p));
        }
        row.addView(img, new LinearLayout.LayoutParams(dp(64), dp(64)));
        TextView t = new TextView(this);
        String w = (p.warning == null || p.warning.isEmpty()) ? "" : "\n⚠️ " + p.warning;
        t.setText(p.name + "  •  " + p.type + "  •  " + Store.fmt(p.time, "hh:mm a")
                + (p.synced ? "  ✓" : "  ⏳") + w);
        t.setTextSize(16);
        t.setTextColor(p.warning != null && !p.warning.isEmpty() ? Color.RED : Color.BLACK);
        t.setPadding(dp(12), 0, 0, 0);
        row.addView(t);
        return row;
    }

    private void showPhoto(Store.Punch p) {
        ImageView big = new ImageView(this);
        big.setImageBitmap(BitmapFactory.decodeFile(p.photoPath));
        big.setAdjustViewBounds(true);
        new AlertDialog.Builder(this)
                .setTitle(p.name + " • " + p.type + " • " + Store.fmt(p.time, "hh:mm a"))
                .setView(big).setPositiveButton("OK", null).show();
    }

    private void confirm(String msg, Runnable yes) {
        new AlertDialog.Builder(this).setMessage(msg)
                .setPositiveButton("Yes", (d, w) -> yes.run())
                .setNegativeButton("No", null).show();
    }

    private void header(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(20);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setTextColor(Color.parseColor("#E76F51"));
        t.setPadding(0, dp(22), 0, dp(6));
        col.addView(t);
    }

    private void note(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(15);
        t.setTextColor(Color.DKGRAY);
        col.addView(t);
    }

    private EditText field(String hint, String value, boolean numberPassword) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setText(value);
        e.setTextColor(Color.BLACK);
        if (numberPassword) e.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        col.addView(e);
        return e;
    }

    private Button button(String label, View.OnClickListener l) {
        Button btn = new Button(this);
        btn.setText(label);
        btn.setAllCaps(false);
        btn.setOnClickListener(l);
        return btn;
    }

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }
}
