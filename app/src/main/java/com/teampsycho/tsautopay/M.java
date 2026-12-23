package com.teampsycho.tsautopay;
import android.app.*;
import android.content.*;
import android.graphics.Color;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.widget.*;
import java.text.SimpleDateFormat;
import java.util.*;
import org.json.*;

public class M extends Activity {
  private LinearLayout root;

  protected void onCreate(Bundle b) {
    super.onCreate(b);
    requestPermissions(new String[]{"android.permission.READ_SMS", "android.permission.POST_NOTIFICATIONS"}, 1);
    ScrollView s = new ScrollView(this);
    root = new LinearLayout(this); root.setOrientation(1); root.setPadding(40, 90, 40, 90);
    s.addView(root); s.setBackgroundColor(Color.parseColor("#0d131f")); setContentView(s);
    if (Api.prefs(this).contains("licence")) home(); else login();
  }

  private TextView text(String t, int size) {
    TextView v = new TextView(this); v.setText(t); v.setTextSize(size); v.setTextColor(Color.WHITE); v.setPadding(0, 12, 0, 12);
    root.addView(v); return v;
  }
  private EditText field(String hint, int type) {
    EditText e = new EditText(this); e.setHint(hint); e.setInputType(type); e.setTextColor(Color.WHITE); e.setHintTextColor(Color.GRAY);
    root.addView(e); return e;
  }
  private void button(String t, Runnable r) {
    Button v = new Button(this); v.setText(t); v.setOnClickListener(x -> r.run()); root.addView(v);
  }
  private void header() {
    root.removeAllViews();
    String logo = Api.prefs(this).getString("logo", null);
    if (logo != null) {
      ImageView i = new ImageView(this);
      try { i.setImageURI(Uri.parse(logo)); } catch (Exception ignored) { }
      root.addView(i, new LinearLayout.LayoutParams(-1, 220));
    }
    text("TS AutoPay", 30);
  }
  private void footer() {
    text("Developed by TEAM PSYCHO\nteampsycho.page.gd", 14).setOnClickListener(
        v -> startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://teampsycho.page.gd"))));
  }

  private void login() {
    header();
    EditText key = field("Licence key", 1), email = field("Owner email", 33), pass = field("Owner password", 129);
    button("Activate", () -> new Thread(() -> {
      try {
        String k = key.getText().toString().trim();
        Api.login(this, email.getText().toString().trim(), pass.getText().toString());
        Api.licence(this, k);
        Api.prefs(this).edit().putString("licence", k).putLong("last", System.currentTimeMillis()).apply();
        runOnUiThread(this::home);
      } catch (Exception e) { toast(e.getMessage()); }
    }).start());
    footer();
  }
  private void toast(String m) { runOnUiThread(() -> Toast.makeText(this, m, 1).show()); }

  private void home() {
    header(); text("Loading...", 16);
    new Thread(() -> {
      try {
        Api.licence(this, Api.prefs(this).getString("licence", ""));
        JSONObject all = Api.get(this, "payments");
        runOnUiThread(() -> show(all == null ? new JSONObject() : all));
      } catch (Exception e) {
        runOnUiThread(() -> {
          header(); text(String.valueOf(e.getMessage()), 18);
          button("Retry", this::home);
          button("Change licence", () -> { stopService(new Intent(this, S.class)); Api.prefs(this).edit().remove("licence").apply(); login(); });
          footer();
        });
      }
    }).start();
  }

  private long start(int field, int back) {
    Calendar c = Calendar.getInstance(TimeZone.getTimeZone("Asia/Dhaka"));
    c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0);
    if (field == Calendar.WEEK_OF_YEAR) while (c.get(Calendar.DAY_OF_WEEK) != Calendar.SATURDAY) c.add(Calendar.DATE, -1);
    if (field == Calendar.MONTH) c.set(Calendar.DATE, 1);
    if (field == Calendar.YEAR) c.set(Calendar.DAY_OF_YEAR, 1);
    c.add(field, -back);
    return c.getTimeInMillis();
  }

  private void show(JSONObject all) {
    startForegroundService(new Intent(this, S.class));
    header();
    List<String> ids = new ArrayList<>(); all.keys().forEachRemaining(ids::add);
    ids.sort((a, b) -> Long.compare(all.optJSONObject(b).optLong("time"), all.optJSONObject(a).optLong("time")));
    long week = start(Calendar.WEEK_OF_YEAR, 0);
    Object[][] ranges = {{"Today", start(Calendar.DATE, 0), Long.MAX_VALUE}, {"Yesterday", start(Calendar.DATE, 1), start(Calendar.DATE, 0)},
        {"This Week", week, Long.MAX_VALUE}, {"Last Week", start(Calendar.WEEK_OF_YEAR, 1), week},
        {"This Month", start(Calendar.MONTH, 0), Long.MAX_VALUE}, {"This Year", start(Calendar.YEAR, 0), Long.MAX_VALUE}, {"Total", 0L, Long.MAX_VALUE}};
    for (Object[] r : ranges) {
      double sum = 0;
      for (String id : ids) {
        JSONObject p = all.optJSONObject(id); long t = p.optLong("time");
        if (t >= (long) r[1] && t < (long) r[2]) sum += p.optDouble("amount");
      }
      text(r[0] + ":  ৳" + String.format(Locale.US, "%,.2f", sum), 20);
    }
    button("Refresh", this::home);
    button("Change Logo", () -> startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE), 2));
    button("Allow 24h Background", () -> startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + getPackageName()))));
    text("Payment History", 22);
    SimpleDateFormat f = new SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US);
    f.setTimeZone(TimeZone.getTimeZone("Asia/Dhaka"));
    for (String id : ids.subList(0, Math.min(100, ids.size()))) {
      JSONObject p = all.optJSONObject(id);
      text(p.optString("method") + "   ৳" + p.optDouble("amount") + "\nTrxID: " + id + "\nFrom: " + p.optString("from") + "\n" + f.format(p.optLong("time")), 15);
    }
    footer();
  }

  protected void onActivityResult(int q, int r, Intent d) {
    if (q == 2 && r == RESULT_OK && d != null) {
      getContentResolver().takePersistableUriPermission(d.getData(), Intent.FLAG_GRANT_READ_URI_PERMISSION);
      Api.prefs(this).edit().putString("logo", d.getData().toString()).apply();
      home();
    }
  }
}
