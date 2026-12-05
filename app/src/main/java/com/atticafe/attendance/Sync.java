package com.atticafe.attendance;

import android.content.Context;
import android.util.Base64;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/** Sends unsent punches to the Google Apps Script web app. Safe to call any time. */
public class Sync {

    private static volatile boolean running = false;

    public interface Done { void done(int sent, String error); }

    public static void runInBackground(Context c, Done cb) {
        final Context app = c.getApplicationContext();
        new Thread(() -> {
            int[] sent = {0};
            String err = run(app, sent);
            if (cb != null) cb.done(sent[0], err);
        }).start();
    }

    /** Returns null when everything went, otherwise the last error. */
    private static String run(Context c, int[] sent) {
        if (running) return null;
        running = true;
        try {
            Store s = Store.get(c);
            String url = s.scriptUrl();
            if (url.isEmpty()) return "Script URL not set";
            String err = null;
            for (Store.Punch p : s.unsynced()) {
                try {
                    JSONObject j = new JSONObject();
                    j.put("key", s.secretKey());
                    j.put("id", p.id);
                    j.put("name", p.name);
                    j.put("type", p.type);
                    j.put("epoch", p.time);
                    j.put("phoneTime", Store.fmt(p.time, "dd-MM-yyyy hh:mm:ss a"));
                    j.put("warning", p.warning == null ? "" : p.warning);
                    j.put("photo", readBase64(p.photoPath));
                    if (post(url, j.toString())) {
                        s.markSynced(p.id);
                        sent[0]++;
                    } else {
                        err = "Sheet rejected (check secret key)";
                        break;
                    }
                } catch (Exception e) {
                    err = "No internet / " + e.getClass().getSimpleName();
                    break; // try again later
                }
            }
            return err;
        } finally {
            running = false;
        }
    }

    private static String readBase64(String path) {
        if (path == null) return "";
        File f = new File(path);
        if (!f.exists()) return "";
        try (InputStream in = new FileInputStream(f)) {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
            return Base64.encodeToString(bos.toByteArray(), Base64.NO_WRAP);
        } catch (Exception e) {
            return "";
        }
    }

    /**
     * Apps Script runs doPost on the first request, then answers with a redirect
     * to where the reply text sits. We follow that redirect with a GET to read {"ok":true}.
     */
    private static boolean post(String url, String body) throws Exception {
        HttpURLConnection con = (HttpURLConnection) new URL(url).openConnection();
        con.setInstanceFollowRedirects(false);
        con.setConnectTimeout(15000);
        con.setReadTimeout(30000);
        con.setRequestMethod("POST");
        con.setDoOutput(true);
        con.setRequestProperty("Content-Type", "text/plain; charset=utf-8");
        try (OutputStream os = con.getOutputStream()) {
            os.write(body.getBytes(StandardCharsets.UTF_8));
        }
        int code = con.getResponseCode();
        String reply;
        if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
            String loc = con.getHeaderField("Location");
            con.disconnect();
            HttpURLConnection g = (HttpURLConnection) new URL(loc).openConnection();
            g.setConnectTimeout(15000);
            g.setReadTimeout(30000);
            reply = read(g.getInputStream());
            g.disconnect();
        } else if (code == 200) {
            reply = read(con.getInputStream());
            con.disconnect();
        } else {
            con.disconnect();
            throw new Exception("HTTP " + code);
        }
        return reply.replace(" ", "").contains("\"ok\":true");
    }

    private static String read(InputStream in) throws Exception {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
        in.close();
        return bos.toString("UTF-8");
    }
}
