package org.smsautomation.app.receiver;

import android.content.*;
import android.provider.Telephony.Sms.Intents;
import android.telephony.SmsMessage;
import android.telephony.SubscriptionManager;
import java.util.*;
import org.smsautomation.app.engine.Engine;

public final class SmsReceiver extends Work {
  @Override
  public void onReceive(Context c, Intent intent) {
    if (!Intents.SMS_RECEIVED_ACTION.equals(intent.getAction())) return;
    dispatch(
        c,
        d -> {
          if (!d.receiving()) return;
          Incoming incoming = parse(intent);
          if (incoming != null) d.receive(incoming.key(), incoming.from(), incoming.text());
        });
  }

  public record Incoming(String key, String from, String text) {}

  public static Incoming parse(Intent intent) {
    if (!Intents.SMS_RECEIVED_ACTION.equals(intent.getAction())) return null;
    SmsMessage[] parts = Intents.getMessagesFromIntent(intent);
    if (parts == null || parts.length == 0 || parts[0] == null) return null;
    String from = Objects.toString(parts[0].getOriginatingAddress(), "");
    StringBuilder body = new StringBuilder(), raw = new StringBuilder();
    for (SmsMessage p : parts) {
      if (p == null
          || p.getMessageBody() == null
          || !from.equals(Objects.toString(p.getOriginatingAddress(), ""))) return null;
      body.append(p.getMessageBody());
      if (p.getPdu() != null)
        raw.append(Base64.getEncoder().encodeToString(p.getPdu())).append('.');
    }
    int sim =
        intent.getIntExtra(
            SubscriptionManager.EXTRA_SUBSCRIPTION_INDEX, intent.getIntExtra("subscription", -1));
    String key =
        Engine.fingerprint(
            from,
            String.valueOf(sim),
            String.valueOf(parts[0].getTimestampMillis()),
            raw.toString(),
            body.toString());
    return new Incoming(key, from, body.toString());
  }
}
