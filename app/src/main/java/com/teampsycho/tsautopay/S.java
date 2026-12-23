package com.teampsycho.tsautopay;
import android.app.*;
import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.*;
import java.util.*;
import java.util.regex.*;
import org.json.*;

public class S extends Service {
  private volatile boolean run;
  private static final Pattern TRX = Pattern.compile("(?:TrxID|TxnID|TxnId|Trx ID|Txn ID|TransactionID)\\s*[:#]?\\s*([A-Z0-9]{6,20})", 2),
      AMT = Pattern.compile("(?:Tk\\.?|BDT|\u09F3)\\s*:?\\s*([0-9][0-9,]*(?:\\.[0-9]+)?)", 2),
      FROM = Pattern.compile("(?:from|Sender)\\s*:?\\s*(?:A/C\\s*:?\\s*)?([0-9*]{6,15})", 2),
      IN = Pattern.compile("\\b(received|credited)\\b", 2);

  public IBinder onBind(Intent i) { return null; }

  public int onStartCommand(Intent i, int f, int id) {
    getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel("ts", "Status", NotificationManager.IMPORTANCE_LOW));
    startForeground(1, note("TS AutoPay Active"));
    if (!run) {
      run = true;
      PowerManager.WakeLock w = getSystemService(PowerManager.class).newWakeLock(1, "ts:run");
      new Thread(() -> {
        w.acquire();
        while (run) {
          String status = "TS AutoPay Active";
          try { tick(); } catch (Exception e) { status = "TS AutoPay: " + e.getMessage(); }
          getSystemService(NotificationManager.class).notify(1, note(status));
          SystemClock.sleep(10000);
        }
        w.release();
      }).start();
    }
    return START_STICKY;
  }

  public void onDestroy() { run = false; }

  private Notification note(String t) {
    return new Notification.Builder(this, "ts").setSmallIcon(android.R.drawable.ic_lock_idle_charging).setContentTitle(t).setOngoing(true)
        .setContentIntent(PendingIntent.getActivity(this, 0, new Intent(this, M.class), PendingIntent.FLAG_IMMUTABLE)).build();
  }

  private void tick() throws Exception {
    SharedPreferences p = Api.prefs(this);
    Api.licence(this, p.getString("licence", ""));
    scan(p);
    match();
  }

  private void scan(SharedPreferences p) throws Exception {
    JSONObject methods = Api.get(this, "methods");
    if (methods == null) throw new Exception("Add a payment method in admin panel");
    long last = p.getLong("last", System.currentTimeMillis()), newest = last;
    try (Cursor c = getContentResolver().query(Uri.parse("content://sms/inbox"), new String[]{"address", "body", "date"},
        "date > ?", new String[]{String.valueOf(last - 60000)}, "date ASC")) {
      while (c != null && c.moveToNext()) {
        String from = String.valueOf(c.getString(0)).trim(), body = String.valueOf(c.getString(1));
        long time = c.getLong(2);
        newest = Math.max(newest, time);
        String method = method(methods, from);
        if (method == null || !IN.matcher(body).find()) continue;
        Matcher t = TRX.matcher(body), a = AMT.matcher(body), n = FROM.matcher(body);
        if (!t.find() || !a.find()) continue;
        String trx = t.group(1).toUpperCase(Locale.ROOT);
        if (Api.get(this, "payments/" + trx) != null) continue;
        Api.patch(this, "payments/" + trx, new JSONObject().put("method", method).put("time", time)
            .put("amount", Double.parseDouble(a.group(1).replace(",", ""))).put("from", n.find() ? n.group(1) : ""));
      }
    }
    p.edit().putLong("last", newest).apply();
  }

  // The sender ID must match exactly, so an SMS from a personal number can never count.
  private String method(JSONObject all, String sender) {
    for (Iterator<String> k = all.keys(); k.hasNext(); ) {
      JSONObject m = all.optJSONObject(k.next());
      if (m == null || !m.optBoolean("on", true)) continue;
      for (String s : m.optString("senders").split(","))
        if (s.trim().equalsIgnoreCase(sender)) return m.optString("name");
    }
    return null;
  }

  // Website order (status Pending) + received SMS with the same TrxID and enough money = Processing
  private void match() throws Exception {
    JSONObject all = Api.query(this, "payments", "orderBy=%22time%22&startAt=" + (System.currentTimeMillis() - 7L * 86400000));
    for (Iterator<String> k = all.keys(); k.hasNext(); ) {
      String trx = k.next();
      JSONObject pay = all.getJSONObject(trx);
      if (pay.has("used")) continue;
      JSONObject found = Api.query(this, "/orders", "orderBy=%22trx%22&equalTo=%22" + trx + "%22");
      for (Iterator<String> o = found.keys(); o.hasNext(); ) {
        String id = o.next();
        JSONObject order = found.getJSONObject(id);
        double price = order.optDouble("amount", 0);
        if (!"Pending".equals(order.optString("status")) || price <= 0 || pay.getDouble("amount") < price) continue;
        JSONObject up = new JSONObject().put("orders/" + id + "/status", "Processing")
            .put("orders/" + id + "/updatedAt", System.currentTimeMillis())
            .put("autopay/payments/" + trx + "/used", id);
        String feed = order.optLong("ts") + "_" + id;
        if (Api.query(this, "/latest/" + feed, "shallow=true").length() > 0) up.put("latest/" + feed + "/status", "Processing");
        Api.patch(this, "", up);
        break;
      }
    }
  }
}
