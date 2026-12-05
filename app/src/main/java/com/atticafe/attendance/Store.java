package com.atticafe.attendance;

import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.os.SystemClock;
import android.provider.Settings;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/** Local database (punches + staff) and settings. Everything lives in app-private storage. */
public class Store extends SQLiteOpenHelper {

    public static final TimeZone IST = TimeZone.getTimeZone("Asia/Kolkata");
    private static Store instance;
    private final Context ctx;

    public static class Punch {
        public String id, name, type, warning, photoPath;
        public long time;
        public boolean synced;
    }

    public static synchronized Store get(Context c) {
        if (instance == null) instance = new Store(c.getApplicationContext());
        return instance;
    }

    private Store(Context c) {
        super(c, "attendance.db", null, 1);
        ctx = c;
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE punches (id TEXT PRIMARY KEY, name TEXT, type TEXT, time INTEGER, " +
                "warning TEXT, photo TEXT, synced INTEGER DEFAULT 0)");
        db.execSQL("CREATE TABLE staff (name TEXT PRIMARY KEY, sort INTEGER)");
        String[] defaults = {"Hassan", "Jabed", "Nahim"};
        for (int i = 0; i < defaults.length; i++) {
            ContentValues v = new ContentValues();
            v.put("name", defaults[i]);
            v.put("sort", i);
            db.insert("staff", null, v);
        }
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int o, int n) { }

    // ---------- staff ----------
    public List<String> staff() {
        List<String> out = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery("SELECT name FROM staff ORDER BY sort, name", null)) {
            while (c.moveToNext()) out.add(c.getString(0));
        }
        return out;
    }

    public void addStaff(String name) {
        ContentValues v = new ContentValues();
        v.put("name", name.trim());
        v.put("sort", 999);
        getWritableDatabase().insertWithOnConflict("staff", null, v, SQLiteDatabase.CONFLICT_IGNORE);
    }

    public void removeStaff(String name) {
        getWritableDatabase().delete("staff", "name=?", new String[]{name});
    }

    // ---------- punches ----------
    public void addPunch(Punch p) {
        ContentValues v = new ContentValues();
        v.put("id", p.id);
        v.put("name", p.name);
        v.put("type", p.type);
        v.put("time", p.time);
        v.put("warning", p.warning);
        v.put("photo", p.photoPath);
        v.put("synced", 0);
        getWritableDatabase().insert("punches", null, v);
    }

    public void markSynced(String id) {
        ContentValues v = new ContentValues();
        v.put("synced", 1);
        getWritableDatabase().update("punches", v, "id=?", new String[]{id});
    }

    public List<Punch> unsynced() {
        return query("synced=0", null, "time ASC");
    }

    public int unsyncedCount() {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT COUNT(*) FROM punches WHERE synced=0", null)) {
            return c.moveToFirst() ? c.getInt(0) : 0;
        }
    }

    public List<Punch> today() {
        return query("time>=?", new String[]{String.valueOf(startOfToday())}, "time DESC");
    }

    /** Last punch of this person today, or null. */
    public Punch lastToday(String name) {
        List<Punch> l = query("name=? AND time>=?",
                new String[]{name, String.valueOf(startOfToday())}, "time DESC LIMIT 1");
        return l.isEmpty() ? null : l.get(0);
    }

    private List<Punch> query(String where, String[] args, String order) {
        List<Punch> out = new ArrayList<>();
        try (Cursor c = getReadableDatabase().query("punches", null, where, args, null, null, order)) {
            while (c.moveToNext()) {
                Punch p = new Punch();
                p.id = c.getString(c.getColumnIndexOrThrow("id"));
                p.name = c.getString(c.getColumnIndexOrThrow("name"));
                p.type = c.getString(c.getColumnIndexOrThrow("type"));
                p.time = c.getLong(c.getColumnIndexOrThrow("time"));
                p.warning = c.getString(c.getColumnIndexOrThrow("warning"));
                p.photoPath = c.getString(c.getColumnIndexOrThrow("photo"));
                p.synced = c.getInt(c.getColumnIndexOrThrow("synced")) == 1;
                out.add(p);
            }
        }
        return out;
    }

    public static long startOfToday() {
        Calendar cal = Calendar.getInstance(IST);
        cal.set(Calendar.HOUR_OF_DAY, 0);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        return cal.getTimeInMillis();
    }

    public static String fmt(long t, String pattern) {
        SimpleDateFormat f = new SimpleDateFormat(pattern, Locale.ENGLISH);
        f.setTimeZone(IST);
        return f.format(new Date(t));
    }

    // ---------- settings ----------
    public SharedPreferences prefs() {
        return ctx.getSharedPreferences("settings", Context.MODE_PRIVATE);
    }

    public String pin()       { return prefs().getString("pin", "1234"); }
    public String scriptUrl() { return prefs().getString("url", ""); }
    public String secretKey() { return prefs().getString("key", ""); }

    // ---------- time tamper check ----------
    /**
     * Returns "" if the clock looks fine, otherwise a warning.
     * Checks: automatic time switched off, or the wall clock jumped since the last punch
     * (compared against the phone's uptime counter, which nobody can change).
     */
    public String timeWarning() {
        StringBuilder w = new StringBuilder();
        int autoTime = Settings.Global.getInt(ctx.getContentResolver(), Settings.Global.AUTO_TIME, 1);
        if (autoTime != 1) w.append("AUTO TIME OFF");

        int boot = Settings.Global.getInt(ctx.getContentResolver(), Settings.Global.BOOT_COUNT, -1);
        long offset = System.currentTimeMillis() - SystemClock.elapsedRealtime();
        SharedPreferences p = prefs();
        int lastBoot = p.getInt("lastBoot", -2);
        long lastOffset = p.getLong("lastOffset", 0);
        if (boot == lastBoot && Math.abs(offset - lastOffset) > 2 * 60 * 1000L) {
            if (w.length() > 0) w.append(" + ");
            w.append("TIME CHANGED");
        }
        p.edit().putInt("lastBoot", boot).putLong("lastOffset", offset).apply();
        return w.toString();
    }
}
