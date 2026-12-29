package org.smsautomation.app.sms;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.telephony.*;
import java.util.*;
import org.smsautomation.app.receiver.Callback;

public class Radio {
  public final Context context;

  public Radio(Context c) {
    context = c;
  }

  public boolean has(String permission) {
    return context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED;
  }

  public boolean allowed() {
    return has(Manifest.permission.RECEIVE_SMS) && has(Manifest.permission.SEND_SMS);
  }

  public boolean supported() {
    return context
        .getPackageManager()
        .hasSystemFeature(
            Build.VERSION.SDK_INT >= 33
                ? PackageManager.FEATURE_TELEPHONY_MESSAGING
                : PackageManager.FEATURE_TELEPHONY);
  }

  public Map<Integer, String> sims() {
    Map<Integer, String> names = new LinkedHashMap<>();
    if (context.checkSelfPermission(Manifest.permission.READ_PHONE_STATE)
        == PackageManager.PERMISSION_GRANTED) {
      try {
        List<SubscriptionInfo> list =
            context.getSystemService(SubscriptionManager.class).getActiveSubscriptionInfoList();
        if (list != null)
          for (SubscriptionInfo s : list)
            names.put(
                s.getSubscriptionId(), s.getDisplayName() + " (#" + s.getSubscriptionId() + ")");
      } catch (RuntimeException ignored) {
        names.clear();
      }
    }
    return names;
  }

  public int resolve(int sim) {
    if (!supported()) return -1;
    if (sim != -1) return sims().containsKey(sim) ? sim : -1;
    int id;
    try {
      id = SubscriptionManager.getDefaultSmsSubscriptionId();
    } catch (RuntimeException ex) {
      return -1;
    }
    return id >= 0 && id != SubscriptionManager.DEFAULT_SUBSCRIPTION_ID ? id : -1;
  }

  @SuppressWarnings("deprecation")
  private SmsManager manager(int sim) {
    if (sim < 0) throw new IllegalArgumentException();
    return Build.VERSION.SDK_INT >= 31
        ? context.getSystemService(SmsManager.class).createForSubscriptionId(sim)
        : SmsManager.getSmsManagerForSubscriptionId(sim);
  }

  public ArrayList<String> split(int id, String body) {
    return manager(id).divideMessage(body);
  }

  public int estimate(int sim, String body) {
    try {
      return split(resolve(sim), body).size();
    } catch (RuntimeException e) {
      return SmsMessage.calculateLength(body, false)[0];
    }
  }

  public static PendingIntent callback(Context c, String token, int part, boolean delivery) {
    Intent i =
        new Intent(c, Callback.class)
            .setAction(delivery ? Callback.DELIVERY : Callback.SENT)
            .setData(
                new Uri.Builder()
                    .scheme("smsautomation")
                    .authority("status")
                    .appendPath(token)
                    .appendPath(String.valueOf(part))
                    .build());
    int flags =
        delivery
            ? (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0)
            : PendingIntent.FLAG_IMMUTABLE;
    return PendingIntent.getBroadcast(c, 0, i, flags);
  }

  public void send(int sim, String dest, ArrayList<String> parts, String token) {
    SmsManager m = manager(sim);
    ArrayList<PendingIntent> sent = new ArrayList<>(), delivery = new ArrayList<>();
    for (int i = 0; i < parts.size(); i++) {
      sent.add(callback(context, token, i, false));
      delivery.add(callback(context, token, i, true));
    }
    if (parts.size() == 1)
      m.sendTextMessage(dest, null, parts.get(0), sent.get(0), delivery.get(0));
    else m.sendMultipartTextMessage(dest, null, parts, sent, delivery);
  }
}
