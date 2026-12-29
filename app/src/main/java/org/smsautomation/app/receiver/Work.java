package org.smsautomation.app.receiver;

import android.content.*;
import android.os.SystemClock;
import java.util.concurrent.*;
import java.util.function.Consumer;
import org.smsautomation.app.database.Store;
import org.smsautomation.app.queue.*;

abstract class Work extends BroadcastReceiver {
  private static final ThreadPoolExecutor pool =
      new ThreadPoolExecutor(0, 1, 3, TimeUnit.SECONDS, new ArrayBlockingQueue<>(96));

  private static void recover(Context c) {
    try {
      RetryJob.schedule(c, 60000);
    } catch (RuntimeException ignored) {
      // A full job quota or unavailable database must not crash the receiver.
      // Boot and opening the UI also reconcile outstanding work.
    }
  }

  void dispatch(Context c, Consumer<Dispatch> action) {
    if (!Store.unlocked(c) && !Store.direct(c)) return;
    PendingResult result = goAsync();
    long deadline = SystemClock.elapsedRealtime() + 2500;
    try {
      pool.execute(
          () -> {
            try {
              synchronized (Store.class) {
                Dispatch d = new Dispatch(Store.get(c));
                action.accept(d);
                d.run(deadline);
              }
            } catch (RuntimeException e) {
              recover(c);
            } finally {
              result.finish();
            }
          });
    } catch (RejectedExecutionException e) {
      result.finish();
      recover(c);
    }
  }
}
