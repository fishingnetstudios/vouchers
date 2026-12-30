package io.github.fishingnetstudios.vouchers.util;

import com.vlkan.rfos.RotatingFileOutputStream;
import com.vlkan.rfos.RotationConfig;
import com.vlkan.rfos.policy.DailyRotationPolicy;
import com.vlkan.rfos.policy.SizeBasedRotationPolicy;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;
import java.util.logging.Level;
import java.util.logging.Logger;

public class PluginLogger {
  private static final long WARNING_INTERVAL = TimeUnit.MINUTES.toNanos(1);

  @FunctionalInterface
  interface Output {
    OutputStream open() throws IOException;
  }

  private final Output output;
  private final Logger diagnostics;
  private final LongSupplier clock;
  private final int maxRecords;
  private final int maxBytes;

  // Producers never acquire the writer monitor or wait for disk I/O.
  private final ArrayDeque<byte[]> queue = new ArrayDeque<>();
  private int queuedBytes;
  private long dropped;
  private boolean closed;

  // Only the serialized writer accesses retry and reporting state.
  private int retrySeconds;
  private long retryAt;
  private long nextWarning;
  private boolean warned;

  public PluginLogger(File dir, Logger diagnostics) {
    this(rotatingOutput(dir), diagnostics, System::nanoTime, 16384, 8 * 1024 * 1024);
  }

  PluginLogger(
      Output output, Logger diagnostics, LongSupplier clock, int maxRecords, int maxBytes) {
    this.output = output;
    this.diagnostics = diagnostics;
    this.clock = clock;
    this.maxRecords = maxRecords;
    this.maxBytes = maxBytes;
  }

  private static Output rotatingOutput(File dir) {
    RotationConfig config =
        RotationConfig.builder()
            .file(dir.getAbsolutePath() + "/latest.log")
            .filePattern(dir.getAbsolutePath() + "/%d{yyyyMMdd-HHmmss.SSS}.log")
            .append(true)
            .policy(new SizeBasedRotationPolicy(1024 * 1024))
            .compress(true)
            .policy(DailyRotationPolicy.getInstance())
            .build();
    return () -> {
      java.nio.file.Files.createDirectories(dir.toPath());
      return new RotatingFileOutputStream(config);
    };
  }

  public void writeRaw(String str, Object... args) {
    byte[] line = (String.format(str, args) + "\n").getBytes(StandardCharsets.UTF_8);
    synchronized (queue) {
      if (closed) return;
      if (queue.size() >= maxRecords || line.length > maxBytes - queuedBytes) {
        dropped++;
        return;
      }
      queue.addLast(line);
      queuedBytes += line.length;
    }
  }

  public ScopedLog scope(String scope) {
    return new ScopedLog(this, scope);
  }

  public synchronized void flush() {
    writePending(false);
  }

  public synchronized void shutdown() {
    writePending(true);
  }

  private void writePending(boolean shutdown) {
    long now = clock.getAsLong();
    byte[][] batch;
    synchronized (queue) {
      if (closed || (!shutdown && retrySeconds > 0 && now - retryAt < 0)) return;
      if (shutdown) closed = true;
      batch = queue.toArray(byte[][]::new);
    }
    if (batch.length > 0) {
      try (OutputStream stream = output.open()) {
        for (byte[] line : batch) stream.write(line);
        stream.flush();
      } catch (IOException | RuntimeException failure) {
        retrySeconds = Math.min(60, retrySeconds == 0 ? 5 : retrySeconds * 2);
        retryAt = clock.getAsLong() + TimeUnit.SECONDS.toNanos(retrySeconds);
        report(shutdown, failure);
        return;
      }
      // A failed flush or close can leave a partial append. Retrying favors duplicates over loss.
      synchronized (queue) {
        for (int i = 0; i < batch.length; i++) queuedBytes -= queue.removeFirst().length;
      }
      retrySeconds = 0;
    }
    report(shutdown, null);
  }

  private void report(boolean shutdown, Throwable failure) {
    long now = clock.getAsLong();
    if (!shutdown && warned && now - nextWarning < 0) return;
    long lost;
    int pending;
    synchronized (queue) {
      lost = dropped;
      dropped = 0;
      pending = queue.size();
    }
    if (failure == null && lost == 0) return;
    warned = true;
    nextWarning = now + WARNING_INTERVAL;
    String message =
        lost == 0
            ? "Voucher audit log write failed."
            : "Voucher audit log dropped " + lost + " incoming record(s) due to capacity limits.";
    if (failure != null) {
      message +=
          shutdown
              ? " Unconfirmed records at shutdown: " + pending + "."
              : " Queued for retry in " + retrySeconds + "s: " + pending + ".";
    }
    diagnostics.log(Level.WARNING, message, failure);
  }
}
