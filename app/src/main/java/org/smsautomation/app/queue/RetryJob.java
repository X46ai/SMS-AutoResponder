package org.smsautomation.app.queue;

import android.app.job.*;
import android.content.*;
import android.os.SystemClock;
import org.smsautomation.app.database.Store;

public final class RetryJob extends JobService {
  public static final int ID = 41;
  private volatile JobParameters current;

  public static void schedule(Context c, long delay) {
    JobScheduler scheduler = c.getSystemService(JobScheduler.class);
    JobInfo info =
        new JobInfo.Builder(ID, new ComponentName(c, RetryJob.class))
            .setMinimumLatency(Math.max(0, delay))
            .setPersisted(true)
            .build();
    if (scheduler.schedule(info) != JobScheduler.RESULT_SUCCESS) throw new IllegalStateException();
  }

  @Override
  public boolean onStartJob(JobParameters p) {
    current = p;
    new Thread(
            () -> {
              boolean retry = false;
              try {
                synchronized (Store.class) {
                  if (current == p && (Store.unlocked(this) || Store.direct(this)))
                    new Dispatch(Store.get(this))
                        .run(SystemClock.elapsedRealtime() + 2000, () -> current == p);
                }
              } catch (RuntimeException e) {
                retry = true;
              } finally {
                if (current == p) jobFinished(p, retry);
              }
            })
        .start();
    return true;
  }

  @Override
  public boolean onStopJob(JobParameters p) {
    if (current == p) current = null;
    return true;
  }
}
