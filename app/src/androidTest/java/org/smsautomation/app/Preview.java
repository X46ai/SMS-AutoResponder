package org.smsautomation.app;

import android.app.*;
import android.content.*;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.*;
import android.view.View;
import android.view.ViewGroup;
import java.io.*;
import org.smsautomation.app.database.Store;
import org.smsautomation.app.engine.Rule;
import org.smsautomation.app.ui.MainActivity;

/** Optional README capture on a disposable emulator with no SMS permissions. */
final class Preview {
  private final Instrumentation runner;
  private Activity activity;

  Preview(Instrumentation runner) {
    this.runner = runner;
  }

  void capture() throws Exception {
    Context c = runner.getTargetContext();
    if (!Build.FINGERPRINT.contains("generic") && !Build.MODEL.contains("sdk"))
      throw new AssertionError("Emulator only");
    if (c.checkSelfPermission(android.Manifest.permission.SEND_SMS) == 0
        || c.checkSelfPermission(android.Manifest.permission.RECEIVE_SMS) == 0
        || c.getDatabasePath("automation.db").exists()
        || Store.direct(c)) throw new AssertionError("Use a fresh install");
    Store s = Store.get(c);
    s.save(
        0,
        new Rule(
            "Alarm",
            "ALARM ACTIEF",
            "+31600000001",
            "Alarm ontvangen",
            true,
            0,
            false,
            0,
            "",
            -1,
            0,
            false));
    s.save(
        0,
        new Rule(
            "Temperatuur",
            "TEMP HOOG",
            "+31600000002",
            "Temperatuur te hoog",
            true,
            0,
            false,
            1,
            "",
            -1,
            0,
            false));
    s.log("RECEIVED", "", "", "", "", 0);
    s.log("SENT", "Alarm", "+31600000001", "SENT", "", 1);
    s.log("DELIVERED", "Alarm", "+31600000001", "DELIVERED", "", 1);
    c.getSharedPreferences("ui", 0).edit().putBoolean("unusedTipSeen", true).apply();
    activity =
        runner.startActivitySync(
            new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    shot("home");
    runner.runOnMainSync(
        () -> ((ViewGroup) activity.findViewById(R.id.nav)).getChildAt(1).performClick());
    shot("rules");
    runner.runOnMainSync(
        () -> ((ViewGroup) activity.findViewById(R.id.nav)).getChildAt(3).performClick());
    runner.runOnMainSync(
        () ->
            ((ViewGroup) ((ViewGroup) activity.findViewById(R.id.page)).getChildAt(1))
                .getChildAt(1)
                .performClick());
    shot("settings");
    runner.runOnMainSync(activity::finish);
  }

  private void shot(String file) throws Exception {
    runner.waitForIdleSync();
    SystemClock.sleep(650);
    runner.waitForIdleSync();
    Bitmap[] bitmap = new Bitmap[1];
    runner.runOnMainSync(
        () -> {
          View view = activity.findViewById(R.id.root);
          bitmap[0] =
              Bitmap.createBitmap(view.getWidth(), view.getHeight(), Bitmap.Config.ARGB_8888);
          view.draw(new Canvas(bitmap[0]));
        });
    try (OutputStream out = activity.openFileOutput(file + ".png", 0)) {
      bitmap[0].compress(Bitmap.CompressFormat.PNG, 100, out);
      bitmap[0].recycle();
    }
  }
}
