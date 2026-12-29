package org.smsautomation.app.receiver;

import android.content.*;
import android.telephony.SmsMessage;
import java.util.List;

public final class Callback extends Work {
  public static final String SENT = "org.smsautomation.app.SENT",
      DELIVERY = "org.smsautomation.app.DELIVERY";

  @Override
  public void onReceive(Context c, Intent i) {
    boolean delivery = DELIVERY.equals(i.getAction());
    if ((!delivery && !SENT.equals(i.getAction())) || i.getData() == null) return;
    List<String> path = i.getData().getPathSegments();
    if (path.size() != 2) return;
    int code = getResultCode();
    dispatch(
        c,
        d -> {
          int value = code;
          if (delivery) {
            byte[] pdu = i.getByteArrayExtra("pdu");
            String format = i.getStringExtra("format");
            if (pdu == null || format == null) return;
            SmsMessage m = SmsMessage.createFromPdu(pdu, format);
            if (m == null || !m.isStatusReportMessage()) return;
            int status = m.getStatus();
            if ("3gpp".equals(format)) {
              if (status >= 32 && status < 64) return;
              value = status == 0 ? 1 : 2;
            } else if ("3gpp2".equals(format)) {
              if ((status >>> 24) == 2) return;
              value = status == (2 << 16) ? 1 : 2;
            } else return;
          }
          d.callback(path.get(0), Integer.parseInt(path.get(1)), delivery, value);
        });
  }
}
