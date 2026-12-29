package org.smsautomation.app;

import android.app.*;
import android.content.*;
import android.os.*;
import java.io.*;
import org.smsautomation.app.database.DeviceChecks;
import org.smsautomation.app.ui.MainActivity;

/** Native instrumentation runner with Android's standard test status protocol. */
public final class Suite extends Instrumentation {
  @Override
  public void onCreate(Bundle b) {
    super.onCreate(b);
    start();
  }

  @Override
  public void onStart() {
    String[] cases = {
      "queue",
      "timeouts",
      "limits",
      "rollback",
      "callbacks",
      "permissions",
      "receiver",
      "priority",
      "echo",
      "partial",
      "resume",
      "retry",
      "cooldown",
      "storage",
      "dashboard"
    };
    int failed = 0;
    for (int i = 0; i < cases.length; i++) {
      Bundle info = new Bundle();
      info.putString("id", "InstrumentationTestRunner");
      info.putString("class", Suite.class.getName());
      info.putString("test", cases[i]);
      info.putInt("numtests", cases.length);
      info.putInt("current", i + 1);
      sendStatus(1, info);
      try {
        if ("dashboard".equals(cases[i])) {
          if (getTargetContext().checkSelfPermission(android.Manifest.permission.SEND_SMS)
              == android.content.pm.PackageManager.PERMISSION_GRANTED) {
            throw new IllegalStateException("Use a fresh emulator without SEND_SMS");
          }
          Activity a =
              startActivitySync(
                  new Intent(getTargetContext(), MainActivity.class)
                      .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
          runOnMainSync(
              () -> {
                if (a.findViewById(R.id.title) == null
                    || ((android.view.ViewGroup) a.findViewById(R.id.page)).getChildCount() == 0)
                  throw new AssertionError("Dashboard");
                android.view.ViewGroup tabs = a.findViewById(R.id.nav);
                if (tabs.getChildCount() != 4) throw new AssertionError("Navigation");
                for (int tabIndex : new int[] {1, 2, 3, 0}) {
                  tabs.getChildAt(tabIndex).performClick();
                  if (!tabs.getChildAt(tabIndex).isSelected()
                      || (a.findViewById(R.id.create).getVisibility() == android.view.View.VISIBLE)
                          != (tabIndex == 1)) throw new AssertionError("Tab " + tabIndex);
                }
                tabs.getChildAt(1).performClick();
                a.findViewById(R.id.create).performClick();
                if (!((android.widget.TextView) a.findViewById(R.id.title))
                    .getText()
                    .equals(a.getString(R.string.new_rule))) throw new AssertionError("New rule");
                a.finish();
              });
        } else DeviceChecks.check(getTargetContext(), cases[i]);
        sendStatus(0, info);
      } catch (Throwable failure) {
        failed++;
        StringWriter trace = new StringWriter();
        failure.printStackTrace(new PrintWriter(trace));
        info.putString("stack", trace.toString());
        sendStatus(-2, info);
      }
    }
    Bundle result = new Bundle();
    result.putString("stream", "Tests: " + cases.length + ", failures: " + failed);
    finish(Activity.RESULT_OK, result);
  }
}
