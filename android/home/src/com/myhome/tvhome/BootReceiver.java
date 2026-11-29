package com.myhome.tvhome;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Restart the phone-control service after boot or app update. */
public class BootReceiver extends BroadcastReceiver {
  @Override public void onReceive(Context c, Intent i) {
    try { c.startForegroundService(new Intent(c, ControlService.class)); } catch (Exception e) { }
  }
}
