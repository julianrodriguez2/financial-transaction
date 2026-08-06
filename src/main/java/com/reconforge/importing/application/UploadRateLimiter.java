package com.reconforge.importing.application;

import java.time.Clock;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.stereotype.Component;

@Component
public class UploadRateLimiter {

  private final UploadRateLimitProperties properties;
  private final Clock clock;
  private final ConcurrentHashMap<String, Window> windows = new ConcurrentHashMap<>();

  public UploadRateLimiter(UploadRateLimitProperties properties, Clock clock) {
    this.properties = properties;
    this.clock = clock;
  }

  public void check(String key) {
    Instant now = clock.instant();
    Window window =
        windows.compute(
            key,
            (ignored, existing) ->
                existing == null || !existing.startedAt().plus(properties.window()).isAfter(now)
                    ? new Window(now, new AtomicInteger())
                    : existing);
    if (window.requests().incrementAndGet() > properties.maximumRequests()) {
      throw new UploadRateLimitExceededException();
    }
  }

  private record Window(Instant startedAt, AtomicInteger requests) {}
}
