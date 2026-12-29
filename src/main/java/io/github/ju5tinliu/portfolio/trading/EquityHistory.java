package io.github.ju5tinliu.portfolio.trading;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

import io.github.ju5tinliu.portfolio.market.PricePoint;

/**
 * The paper account's total value over time, saved to a CSV file so the chart keeps its history
 * between runs. Values recorded less than a minute apart replace each other, which keeps the
 * latest value current without storing a point for every refresh.
 */
public class EquityHistory {

  static final Duration SPACING = Duration.ofMinutes(1);

  private final File file;
  private final List<PricePoint> points = new ArrayList<>();
  private String lastError = "";

  /** Loads the history from a file, skipping lines that can't be read. */
  public EquityHistory(File file) {
    this.file = file;
    if (!file.isFile()) {
      return;
    }
    try {
      for (String line : Files.readAllLines(file.toPath(), StandardCharsets.UTF_8)) {
        String[] parts = line.split(",");
        try {
          if (parts.length == 2) {
            points.add(new PricePoint(Instant.parse(parts[0]), Double.parseDouble(parts[1])));
          }
        } catch (DateTimeParseException | NumberFormatException e) {
          // A damaged line loses one point, not the whole history.
        }
      }
    } catch (IOException e) {
      lastError = e.getMessage();
    }
  }

  /** Records the account value, saving to disk when a new point is added. */
  public synchronized void record(Instant time, double value) {
    int n = points.size();
    if (n >= 2 && Duration.between(points.get(n - 2).time(), time).compareTo(SPACING) < 0) {
      points.set(n - 1, new PricePoint(time, value));
      return;
    }
    points.add(new PricePoint(time, value));
    save();
  }

  private void save() {
    StringBuilder csv = new StringBuilder();
    for (PricePoint p : points) {
      csv.append(p.time()).append(',').append(p.value()).append('\n');
    }
    try {
      Path target = file.toPath().toAbsolutePath();
      Files.createDirectories(target.getParent());
      Path temp = Files.createTempFile(target.getParent(), "equity", ".tmp");
      try {
        Files.writeString(temp, csv, StandardCharsets.UTF_8);
        Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING,
            StandardCopyOption.ATOMIC_MOVE);
      } finally {
        Files.deleteIfExists(temp);
      }
    } catch (IOException e) {
      lastError = e.getMessage();
    }
  }

  /** Returns the points recorded at or after a time, oldest first. */
  public synchronized List<PricePoint> since(Instant from) {
    List<PricePoint> result = new ArrayList<>();
    for (PricePoint p : points) {
      if (!p.time().isBefore(from)) {
        result.add(p);
      }
    }
    return result;
  }

  /** Returns the last error reading or saving the file, or an empty string. */
  public synchronized String getLastError() {
    return lastError;
  }
}
