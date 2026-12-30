package org.smsautomation.app;

import android.app.*;
import android.content.*;
import android.os.*;
import java.io.*;
import org.smsautomation.app.database.DeviceChecks;
import org.smsautomation.app.ui.MainActivity;

/** Native instrumentation runner with Android's standard test status protocol. */
public final class Suite extends Instrumentation {
  private boolean screenshots;

  @Override
  public void onCreate(Bundle b) {
    super.onCreate(b);
    screenshots = b != null && "true".equals(b.getString("screenshots"));
    start();
  }

  private static android.widget.TextView findLabel(android.view.View view, String text) {
    if (view instanceof android.widget.TextView t && text.contentEquals(t.getText())) return t;
    if (view instanceof android.view.ViewGroup g)
      for (int i = 0; i < g.getChildCount(); i++) {
        android.widget.TextView found = findLabel(g.getChildAt(i), text);
        if (found != null) return found;
      }
    return null;
  }

  @Override
  public void onStart() {
    if (screenshots) {
      try {
        new Preview(this).capture();
        finish(Activity.RESULT_OK, new Bundle());
      } catch (Exception e) {
        throw new AssertionError(e);
      }
      return;
    }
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
                tabs.getChildAt(3).performClick();
                android.view.View page = a.findViewById(R.id.page);
                for (int target :
                    new int[] {
                      R.string.settings,
                      R.string.test,
                      R.string.queue,
                      R.string.diagnostics,
                      R.string.about
                    }) {
                  findLabel(page, a.getString(target)).performClick();
                  if (a.findViewById(R.id.back).getVisibility() != android.view.View.VISIBLE)
                    throw new AssertionError("Back");
                  if (target == R.string.settings) {
                    android.widget.Switch first =
                        (android.widget.Switch) findLabel(page, a.getString(R.string.first));
                    boolean initial = first.isChecked();
                    first.performClick();
                    if (org.smsautomation.app.database.Store.get(a).options().first() == initial)
                      throw new AssertionError("Autosave");
                    findLabel(page, a.getString(R.string.first)).performClick();
                  }
                  a.findViewById(R.id.back).performClick();
                  if (!tabs.getChildAt(3).isSelected()) throw new AssertionError("Return to More");
                }
                tabs.getChildAt(1).performClick();
                a.findViewById(R.id.create).performClick();
                if (!((android.widget.TextView) a.findViewById(R.id.title))
                    .getText()
                    .equals(a.getString(R.string.new_rule))) throw new AssertionError("New rule");
                java.util.function.IntFunction<android.widget.EditText> field =
                    label -> page.findViewById(findLabel(page, a.getString(label)).getLabelFor());
                field.apply(R.string.name).setText("Counter");
                field.apply(R.string.query).setText("ALARM");
                field.apply(R.string.number).setText("+31600000001");
                android.widget.EditText body = field.apply(R.string.body);
                body.setText(new String(new char[250]).replace((char) 0, 'a'));
                if (findLabel(page, a.getString(R.string.sms_multi, 250, 306, 2)) == null)
                  throw new AssertionError("Multipart");
                body.setText("漢");
                if (findLabel(page, a.getString(R.string.sms_single, 1, 70)) == null)
                  throw new AssertionError("Unicode");
                a.findViewById(R.id.back).performClick();
                if (findLabel(page, "Counter") == null) throw new AssertionError("Rule autosave");
                if (!(((android.view.ViewGroup) page).getChildAt(0).getTag() instanceof Long))
                  throw new AssertionError("The first row must be a draggable rule");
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
