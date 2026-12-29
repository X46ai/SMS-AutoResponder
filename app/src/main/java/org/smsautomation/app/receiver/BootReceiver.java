package org.smsautomation.app.receiver;

import android.content.*;

public final class BootReceiver extends Work {
  @Override
  public void onReceive(Context c, Intent i) {
    String a = i.getAction();
    if (Intent.ACTION_BOOT_COMPLETED.equals(a)
        || Intent.ACTION_LOCKED_BOOT_COMPLETED.equals(a)
        || Intent.ACTION_MY_PACKAGE_REPLACED.equals(a)) dispatch(c, d -> {});
  }
}
