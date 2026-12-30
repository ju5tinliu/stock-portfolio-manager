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
import java.util.Comparator;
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
   * @param description the company or fund name
   * @param type the security type, e.g. Common Stock or ETP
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

  /** Creates a directory saved to {@code symbols_US.tsv} in the working folder. */
  public SymbolDirectory(FinnhubClient client) {
    this(client, new File("symbols_US.tsv"), DEFAULT_MAX_AGE, Clock.systemUTC());
  }

  /**
   * Creates a directory that saves the list to {@code cacheFile} and downloads it again once the
   * saved copy is older than {@code maxAge}.
   */
  public SymbolDirectory(FinnhubClient client, File cacheFile, Duration maxAge, Clock clock) {
    this.client = client;
    this.cacheFile = cacheFile;
    this.maxAge = maxAge;
    this.clock = clock;
  }

  /** Returns the number of listed symbols, loading the list if needed. */
  public int size() throws IOException {
    return load().size();
  }

  /** Finds a listing by ticker, ignoring case. */
  public Optional<Listing> find(String symbol) throws IOException {
    return Optional.ofNullable(load().get(symbol.trim().toUpperCase(Locale.ROOT)));
  }

  /**
   * Searches by ticker or name. An exact ticker match comes first. For queries of up to three
   * letters, tickers starting with the query come next, then names starting with it; longer
   * queries are more likely a company name, so those two groups swap. Names containing the query
   * come last. Within the middle groups, company shares come before funds and other securities,
   * then shorter tickers and names come first, so "MSF" finds MSFT before the MSFT-tracking ETFs
   * and "APPLE INC" comes before "APPLE HOSPITALITY REIT INC".
   */
  public List<Listing> search(String query, int limit) throws IOException {
    String q = query.trim().toUpperCase(Locale.ROOT);
    if (q.isEmpty() || limit <= 0) {
      return Collections.emptyList();
    }
    List<Listing> exact = new ArrayList<>();
    List<Listing> symbolStart = new ArrayList<>();
    List<Listing> nameStart = new ArrayList<>();
    List<Listing> nameContains = new ArrayList<>();
    for (Listing listing : load().values()) { // sorted by symbol
      String name = listing.description().toUpperCase(Locale.ROOT);
      if (listing.symbol().equals(q)) {
        exact.add(listing);
      } else if (listing.symbol().startsWith(q)) {
        symbolStart.add(listing);
      } else if (name.startsWith(q)) {
        nameStart.add(listing);
      } else if (name.contains(q)) {
        nameContains.add(listing);
      }
    }
    symbolStart.sort(Comparator.comparingInt(SymbolDirectory::kindRank)
        .thenComparingInt(l -> l.symbol().length()));
    nameStart.sort(Comparator.comparingInt(SymbolDirectory::kindRank)
        .thenComparingInt(l -> l.description().length()));
    List<Listing> results = new ArrayList<>(exact);
    if (q.length() <= 3) {
      results.addAll(symbolStart);
      results.addAll(nameStart);
    } else {
      results.addAll(nameStart);
      results.addAll(symbolStart);
    }
    results.addAll(nameContains);
    return results.size() > limit ? results.subList(0, limit) : results;
  }

  private static int kindRank(Listing listing) {
    return switch (listing.type()) {
      case "Common Stock", "ADR", "REIT" -> 0;
      default -> 1;
    };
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
