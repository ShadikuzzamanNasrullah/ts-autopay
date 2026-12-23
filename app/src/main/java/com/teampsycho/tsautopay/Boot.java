package com.teampsycho.tsautopay;
import android.content.*;
public class Boot extends BroadcastReceiver {
  public void onReceive(Context c, Intent i) {
    if (Api.prefs(c).contains("refresh")) c.startForegroundService(new Intent(c, S.class));
  }
}
