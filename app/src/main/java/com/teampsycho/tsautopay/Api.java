package com.teampsycho.tsautopay;
import android.content.*;
import java.io.*;
import java.net.*;
import java.util.Scanner;
import org.json.*;

final class Api {
  // ===== PUT YOUR FIREBASE VALUES HERE =====
  static final String KEY = "AIzaSyAgSLJcuKMl7EFPTqjGFVPEo07o4nR4MLQ";
  static final String DB = "https://szn-gfx-default-rtdb.firebaseio.com";

  private static String token; private static long until, offset;
  static SharedPreferences prefs(Context c) { return c.getSharedPreferences("ts", 0); }

  static String http(String method, String url, String body) throws Exception {
    HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection();
    h.setConnectTimeout(15000); h.setReadTimeout(15000);
    if (method.equals("PATCH")) { h.setRequestMethod("POST"); h.setRequestProperty("X-HTTP-Method-Override", "PATCH"); }
    else h.setRequestMethod(method);
    if (body != null) {
      h.setDoOutput(true); h.setRequestProperty("Content-Type", "application/json");
      try (OutputStream o = h.getOutputStream()) { o.write(body.getBytes("UTF-8")); }
    }
    if (h.getResponseCode() >= 300) throw new IOException("Server error " + h.getResponseCode());
    if (h.getDate() > 0) offset = h.getDate() - System.currentTimeMillis();
    try (Scanner s = new Scanner(h.getInputStream(), "UTF-8").useDelimiter("\\A")) { return s.hasNext() ? s.next() : ""; }
  }

  static void login(Context c, String email, String pass) throws Exception {
    JSONObject r = new JSONObject(http("POST", "https://identitytoolkit.googleapis.com/v1/accounts:signInWithPassword?key=" + KEY,
        new JSONObject().put("email", email).put("password", pass).put("returnSecureToken", true).toString()));
    prefs(c).edit().putString("refresh", r.getString("refreshToken")).apply();
    token = null;
  }

  private static synchronized String token(Context c) throws Exception {
    if (token == null || System.currentTimeMillis() > until) {
      JSONObject r = new JSONObject(http("POST", "https://securetoken.googleapis.com/v1/token?key=" + KEY,
          new JSONObject().put("grant_type", "refresh_token").put("refresh_token", prefs(c).getString("refresh", "")).toString()));
      token = r.getString("id_token"); until = System.currentTimeMillis() + 50 * 60000;
    }
    return token;
  }

  private static String url(Context c, String path) throws Exception { return DB + "/" + (path.startsWith("/") || path.isEmpty() ? path.replaceFirst("/", "") : "autopay/" + path) + ".json?auth=" + token(c); }
  static JSONObject get(Context c, String path) throws Exception {
    String s = http("GET", url(c, path), null);
    return s.startsWith("{") ? new JSONObject(s) : null;
  }
  static JSONObject query(Context c, String path, String q) throws Exception {
    String s = http("GET", url(c, path) + "&" + q, null);
    return s.startsWith("{") ? new JSONObject(s) : new JSONObject();
  }
  static void patch(Context c, String path, JSONObject v) throws Exception { http("PATCH", url(c, path), v.toString()); }

  /** Checks the licence on the server; throws if it is missing, disabled or expired. */
  static void licence(Context c, String key) throws Exception {
    if (!key.matches("[A-Za-z0-9_-]{4,40}")) throw new Exception("Invalid licence key");
    JSONObject l = get(c, "licenses/" + key);
    if (l == null || !l.optBoolean("active")) throw new Exception("Invalid licence key");
    long exp = l.optLong("expires");
    if (exp > 0 && System.currentTimeMillis() + offset > exp) throw new Exception("Licence expired");
  }
}
