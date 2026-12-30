package io.github.fishingnetstudios.vouchers.util;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PluginLoggerTest {
  private final Logger warnings = mock(Logger.class);
  private final ByteArrayOutputStream file = new ByteArrayOutputStream();
  private long now;

  private PluginLogger logger(PluginLogger.Output output) {
    return new PluginLogger(output, warnings, () -> now, 2, 16);
  }

  @Test
  void keepsOldestAndReportsSuppressedDrops() {
    var log = logger(() -> file);
    log.writeRaw("a");
    log.writeRaw("b");
    log.writeRaw("c");
    log.flush();
    assertEquals("a\nb\n", file.toString(StandardCharsets.UTF_8));
    verify(warnings).log(eq(Level.WARNING), contains("dropped 1"), isNull(Throwable.class));
    log.writeRaw("1234567890123456");
    log.writeRaw("1234567890123456");
    log.flush();
    verifyNoMoreInteractions(warnings);
    now = TimeUnit.MINUTES.toNanos(1);
    log.flush();
    verify(warnings).log(eq(Level.WARNING), contains("dropped 2"), isNull(Throwable.class));
  }

  @Test
  void byteCapacityIncludesUtf8AndNewlinesAndIsReclaimed() {
    var log = logger(() -> file);
    log.writeRaw("é".repeat(7) + "a");
    log.writeRaw("b");
    log.flush();
    log.writeRaw("c");
    log.flush();
    assertEquals("é".repeat(7) + "a\nc\n", file.toString(StandardCharsets.UTF_8));
  }

  @Test
  void backoffAndRecoveryPreserveOrder() {
    var attempts = new AtomicInteger();
    var log =
        logger(() -> {
          if (attempts.incrementAndGet() <= 2) throw new IOException("full");
          return file;
        });
    log.writeRaw("one");
    log.flush();
    log.writeRaw("two");
    log.flush();
    assertEquals(1, attempts.get());
    now = TimeUnit.SECONDS.toNanos(5);
    log.flush();
    now = TimeUnit.SECONDS.toNanos(14);
    log.flush();
    assertEquals(2, attempts.get());
    now = TimeUnit.SECONDS.toNanos(15);
    log.flush();
    log.flush();
    assertEquals(3, attempts.get());
    assertEquals("one\ntwo\n", file.toString(StandardCharsets.UTF_8));
    verify(warnings, times(1)).log(eq(Level.WARNING), contains("retry"), any(Throwable.class));
  }

  @Test
  void failedFlushAndCloseRetainBatchForFinalAttempt() throws Exception {
    var flushFailure = mock(OutputStream.class);
    doThrow(new IOException("flush")).when(flushFailure).flush();
    var closeFailure = mock(OutputStream.class);
    doThrow(new IOException("close")).when(closeFailure).close();
    var attempts = new AtomicInteger();
    var log =
        logger(() ->
            switch (attempts.getAndIncrement()) {
              case 0 -> flushFailure;
              case 1 -> closeFailure;
              default -> file;
            });
    log.writeRaw("one");
    log.flush();
    now = TimeUnit.SECONDS.toNanos(5);
    log.flush();
    log.shutdown();
    log.flush();
    assertEquals("one\n", file.toString(StandardCharsets.UTF_8));
    assertEquals(3, attempts.get());
  }

  @Test
  void shutdownReportsUnconfirmedRecordsEvenDuringBackoff() {
    var log =
        logger(() -> {
          throw new IllegalStateException("unavailable");
        });
    log.writeRaw("one");
    log.flush();
    log.shutdown();
    verify(warnings)
        .log(
            eq(Level.WARNING),
            contains("Unconfirmed records at shutdown: 1"),
            any(Throwable.class));
  }

  @Test
  void producersCanEnqueueWhileWritingWithoutExceedingCapacity() throws Exception {
    var stream = mock(OutputStream.class);
    var log = logger(() -> stream);
    doAnswer(
            call -> {
              var producer =
                  Thread.ofPlatform()
                      .start(() -> {
                        log.writeRaw("two");
                        log.writeRaw("three");
                      });
              producer.join(3000);
              assertFalse(producer.isAlive());
              return null;
            })
        .when(stream)
        .flush();
    log.writeRaw("one");
    log.flush();
    verify(stream).write("one\n".getBytes(StandardCharsets.UTF_8));
    verify(warnings).log(eq(Level.WARNING), contains("dropped 1"), isNull(Throwable.class));
    doNothing().when(stream).flush();
    log.flush();
    verify(stream).write("two\n".getBytes(StandardCharsets.UTF_8));
  }

  @Test
  void rotatingOutputAppendsAcrossFlushes(@TempDir Path dir) throws IOException {
    var logs = dir.resolve("logs");
    var log = new PluginLogger(logs.toFile(), warnings);
    log.writeRaw("first");
    log.flush();
    log.writeRaw("second");
    log.shutdown();
    assertEquals("first\nsecond\n", Files.readString(logs.resolve("latest.log")));
    verifyNoInteractions(warnings);
  }
}
