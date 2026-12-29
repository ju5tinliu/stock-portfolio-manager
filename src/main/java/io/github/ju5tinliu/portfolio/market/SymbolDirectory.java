package io.github.ju5tinliu.portfolio.market;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

/**
 * The list of US-listed tickers Finnhub supports, from its {@code /stock/symbol} endpoint.
 * The list is saved to a file and reused for a week, so it costs one API call per week.
 */
public class SymbolDirectory {

  /**
   * One listed security.
   *
   * @param symbol      the ticker
   * @param description the company or fund name
   * @param type        the security type, e.g. Common Stock or ETP
   */
  public record Listing(String symbol, String description, String type) {
  }

  /** How long the saved list is used before it is downloaded again. */
  public static final Duration DEFAULT_MAX_AGE = Duration.ofDays(7);

  private final FinnhubClient client;
  private final File cacheFile;
  private final Duration maxAge;
  private final Clock clock;
  private volatile Map<String, Listing> listings;

  /**
   * Creates a directory saved to {@code symbols_US.tsv} in the working folder.
   *
   * @param client the Finnhub client
   */
  public SymbolDirectory(FinnhubClient client) {
    this(client, new File("symbols_US.tsv"), DEFAULT_MAX_AGE, Clock.systemUTC());
  }

  /**
   * Creates a directory.
   *
   * @param client    the Finnhub client
   * @param cacheFile where the list is saved
   * @param maxAge    how long the saved list is used before downloading again
   * @param clock     the clock used to age the saved list
   */
  public SymbolDirectory(FinnhubClient client, File cacheFile, Duration maxAge, Clock clock) {
    this.client = client;
    this.cacheFile = cacheFile;
    this.maxAge = maxAge;
    this.clock = clock;
  }

  /**
   * Returns the number of listed symbols, loading the list if needed.
   *
   * @return the number of symbols
   * @throws IOException if the list can't be loaded
   */
  public int size() throws IOException {
    return load().size();
  }

  /**
   * Finds a symbol.
   *
   * @param symbol the ticker, in any case
   * @return the listing, if the symbol is listed
   * @throws IOException if the list can't be loaded
   */
  public Optional<Listing> find(String symbol) throws IOException {
    return Optional.ofNullable(load().get(symbol.trim().toUpperCase(Locale.ROOT)));
  }

  /**
   * Searches by ticker or name. An exact ticker match comes first, then tickers starting with
   * the query, then names containing it.
   *
   * @param query part of a ticker or company name
   * @param limit the most results to return
   * @return matching listings
   * @throws IOException if the list can't be loaded
   */
  public List<Listing> search(String query, int limit) throws IOException {
    String q = query.trim().toUpperCase(Locale.ROOT);
    if (q.isEmpty() || limit <= 0) {
      return Collections.emptyList();
    }
    List<Listing> exact = new ArrayList<>();
    List<Listing> prefix = new ArrayList<>();
    List<Listing> name = new ArrayList<>();
    for (Listing listing : load().values()) { // sorted by symbol
      if (listing.symbol().equals(q)) {
        exact.add(listing);
      } else if (listing.symbol().startsWith(q)) {
        prefix.add(listing);
      } else if (listing.description().toUpperCase(Locale.ROOT).contains(q)) {
        name.add(listing);
      }
    }
    List<Listing> results = new ArrayList<>(exact);
    results.addAll(prefix);
    results.addAll(name);
    return results.size() > limit ? results.subList(0, limit) : results;
  }

  private Map<String, Listing> load() throws IOException {
    Map<String, Listing> loaded = listings;
    if (loaded != null) {
      return loaded;
    }
    synchronized (this) {
      if (listings == null) {
        listings = Collections.unmodifiableMap(readOrDownload());
      }
      return listings;
    }
  }

  private Map<String, Listing> readOrDownload() throws IOException {
    if (cacheFile.isFile() && isFresh()) {
      return readFile();
    }
    try {
      Map<String, Listing> downloaded = download();
      writeFile(downloaded);
      return downloaded;
    } catch (IOException e) {
      if (cacheFile.isFile()) {
        return readFile(); // an old list is better than none
      }
      throw e;
    }
  }

  private boolean isFresh() {
    Instant modified = Instant.ofEpochMilli(cacheFile.lastModified());
    return Duration.between(modified, clock.instant()).compareTo(maxAge) < 0;
  }

  private Map<String, Listing> download() throws IOException {
    Object json = client.getJson("/stock/symbol", Map.of("exchange", "US"));
    if (!(json instanceof List)) {
      throw new IOException("Unexpected symbol list from Finnhub.");
    }
    Map<String, Listing> result = new TreeMap<>();
    for (Object item : (List<?>) json) {
      if (item instanceof Map) {
        Map<?, ?> fields = (Map<?, ?>) item;
        String symbol = text(fields.get("symbol")).toUpperCase(Locale.ROOT);
        if (!symbol.isEmpty()) {
          result.put(symbol, new Listing(symbol, text(fields.get("description")),
                  text(fields.get("type"))));
        }
      }
    }
    if (result.isEmpty()) {
      throw new IOException("Finnhub returned an empty symbol list.");
    }
    return result;
  }

  private static String text(Object value) {
    // Tabs and line breaks would break the saved file's format.
    return value instanceof String ? ((String) value).replaceAll("[\\t\\r\\n]+", " ").trim() : "";
  }

  private Map<String, Listing> readFile() throws IOException {
    Map<String, Listing> result = new TreeMap<>();
    for (String line : Files.readAllLines(cacheFile.toPath(), StandardCharsets.UTF_8)) {
      String[] parts = line.split("\t", -1);
      if (parts.length == 3 && !parts[0].isEmpty()) {
        result.put(parts[0], new Listing(parts[0], parts[1], parts[2]));
      }
    }
    return result;
  }

  private void writeFile(Map<String, Listing> data) throws IOException {
    StringBuilder sb = new StringBuilder();
    for (Listing l : data.values()) {
      sb.append(l.symbol()).append('\t').append(l.description()).append('\t')
              .append(l.type()).append('\n');
    }
    Path target = cacheFile.toPath().toAbsolutePath();
    Path temp = Files.createTempFile(target.getParent(), "symbols", ".tmp");
    try {
      Files.writeString(temp, sb.toString(), StandardCharsets.UTF_8);
      Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING,
              StandardCopyOption.ATOMIC_MOVE);
    } finally {
      Files.deleteIfExists(temp);
    }
  }
}
