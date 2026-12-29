package io.github.ju5tinliu.portfolio.controller;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;
import java.util.concurrent.TimeUnit;

import io.github.ju5tinliu.portfolio.model.MarketDates;
import io.github.ju5tinliu.portfolio.model.Portfolio;
import io.github.ju5tinliu.portfolio.model.Stock;

/**
 * Fetches daily stock prices from the Alpha Vantage API and caches each symbol's data in a
 * CSV file for a day, so repeated lookups don't use up the API's rate limit.
 *
 * <p>If the API returns an error (for example, the rate limit was reached), nothing is written
 * to the cache, and any older cached data for that symbol is used instead.
 */
public class AlphaVantageControllerImpl implements IAlphaVantageController {

  /**
   * Name of the environment variable that holds the Alpha Vantage API key.
   * A free key can be requested at https://www.alphavantage.co/support/#api-key.
   */
  public static final String API_KEY_ENV = "ALPHAVANTAGE_API_KEY";

  /** Downloads the raw CSV text for a symbol. Replaceable in tests. */
  @FunctionalInterface
  public interface CsvDownloader {
    /**
     * Downloads daily price data for a symbol.
     *
     * @param symbol the stock symbol
     * @return the response body
     * @throws IOException on network failure
     */
    String download(String symbol) throws IOException;
  }

  private final File cacheDir;
  private final CsvDownloader downloader;

  /** Creates a controller that caches data in the current folder and calls the real API. */
  public AlphaVantageControllerImpl() {
    this(new File("."), AlphaVantageControllerImpl::downloadFromApi);
  }

  /**
   * Creates a controller with a specific cache folder and download function.
   *
   * @param cacheDir   folder for the data_SYMBOL.csv cache files
   * @param downloader function that downloads CSV text for a symbol
   */
  public AlphaVantageControllerImpl(File cacheDir, CsvDownloader downloader) {
    if (cacheDir == null || downloader == null) {
      throw new IllegalArgumentException("Cache folder and downloader are required.");
    }
    this.cacheDir = cacheDir;
    this.downloader = downloader;
  }

  /**
   * Reads the API key from the {@value #API_KEY_ENV} environment variable, or from the
   * {@code alphavantage.apikey} system property. Without a key, requests are sent with
   * Alpha Vantage's "demo" key, which the API rejects for these requests, so only
   * previously cached data is available.
   *
   * @return the API key to use for requests
   */
  private static String resolveApiKey() {
    String key = System.getenv(API_KEY_ENV);
    if (key == null || key.isBlank()) {
      key = System.getProperty("alphavantage.apikey");
    }
    if (key == null || key.isBlank()) {
      System.err.println("Warning: " + API_KEY_ENV + " is not set, so new price data can't be "
              + "downloaded. Get a free key at https://www.alphavantage.co/support/#api-key");
      return "demo";
    }
    return key.trim();
  }

  private static String downloadFromApi(String symbol) throws IOException {
    String url = "https://www.alphavantage.co/query?function=TIME_SERIES_DAILY"
            + "&datatype=csv&symbol=" + URLEncoder.encode(symbol, StandardCharsets.UTF_8)
            + "&apikey=" + URLEncoder.encode(resolveApiKey(), StandardCharsets.UTF_8);
    HttpURLConnection conn = (HttpURLConnection) URI.create(url).toURL().openConnection();
    conn.setRequestMethod("GET");
    conn.setConnectTimeout(10_000);
    conn.setReadTimeout(30_000);
    try (InputStream in = conn.getInputStream()) {
      return new String(in.readAllBytes(), StandardCharsets.UTF_8);
    } finally {
      conn.disconnect();
    }
  }

  /**
   * Fetches data for a symbol from the user and prints it. Kept as a small manual check.
   *
   * @param args the command line arguments
   */
  public static void main(String[] args) {
    AlphaVantageControllerImpl demo = new AlphaVantageControllerImpl();
    Scanner scanner = new Scanner(System.in);
    System.out.print("Enter the stock symbol: ");
    String symbol = Portfolio.normalizeSymbol(scanner.nextLine());
    demo.fetchStockData(symbol);
    demo.readDataFromCSV(demo.cacheFile(symbol).getPath());
  }

  private File cacheFile(String symbol) {
    return new File(cacheDir, "data_" + symbol + ".csv");
  }

  /**
   * Checks whether a cache file exists and is less than a day old.
   *
   * @param csvFilePath the path to the CSV file
   * @return true if the file is fresh
   */
  @Override
  public boolean isDataUpToDate(String csvFilePath) {
    File file = new File(csvFilePath);
    if (!file.isFile()) {
      return false;
    }
    long ageMillis = System.currentTimeMillis() - file.lastModified();
    return TimeUnit.MILLISECONDS.toDays(ageMillis) < 1;
  }

  /**
   * Downloads data for a symbol and writes it to a file. The file is only replaced if the
   * response is real CSV price data.
   *
   * @param symbol      the stock symbol
   * @param csvFilePath where to write the data
   * @throws IOException if the download fails or the API returned an error message
   */
  @Override
  public void fetchAndStoreData(String symbol, String csvFilePath) throws IOException {
    String sym = Portfolio.normalizeSymbol(symbol);
    if (csvFilePath == null || csvFilePath.isBlank()) {
      throw new IOException("File path cannot be empty");
    }
    String body = downloader.download(sym);
    if (body == null || !body.stripLeading().startsWith("timestamp")) {
      String detail = body == null ? "empty response" : body.strip();
      if (detail.length() > 200) {
        detail = detail.substring(0, 200) + "...";
      }
      throw new IOException("Alpha Vantage returned no price data for " + sym + ": " + detail);
    }
    Path target = new File(csvFilePath).getAbsoluteFile().toPath();
    Files.createDirectories(target.getParent());
    Path tmp = Files.createTempFile(target.getParent(), "data_", ".tmp");
    try {
      Files.writeString(tmp, body, StandardCharsets.UTF_8);
      Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
    } finally {
      Files.deleteIfExists(tmp);
    }
  }

  /**
   * Returns daily price data for a symbol, downloading it if the cache is missing or more than
   * a day old. If the download fails, older cached data is used when available.
   *
   * @param symbol the stock symbol
   * @return the daily data, newest first as returned by the API; empty if none is available
   * @throws IllegalArgumentException if the symbol is not a valid ticker format
   */
  @Override
  public List<Stock> fetchStockData(String symbol) {
    String sym = Portfolio.normalizeSymbol(symbol);
    File file = cacheFile(sym);
    if (!isDataUpToDate(file.getPath())) {
      try {
        fetchAndStoreData(sym, file.getPath());
      } catch (IOException e) {
        System.err.println(e.getMessage()
                + (file.isFile() ? " Using older cached data." : ""));
      }
    }
    return file.isFile() ? parseCsv(sym, file) : new ArrayList<>();
  }

  private static List<Stock> parseCsv(String symbol, File file) {
    List<Stock> stockData = new ArrayList<>();
    try (BufferedReader br = new BufferedReader(new FileReader(file, StandardCharsets.UTF_8))) {
      String line;
      while ((line = br.readLine()) != null) {
        String[] f = line.trim().split(",");
        if (f.length < 6 || !MarketDates.isValid(f[0])) {
          continue; // header or malformed line
        }
        try {
          Stock stock = new Stock();
          stock.setSymbol(symbol);
          stock.setTimestamp(f[0]);
          stock.setOpen(Double.parseDouble(f[1]));
          stock.setHigh(Double.parseDouble(f[2]));
          stock.setLow(Double.parseDouble(f[3]));
          stock.setClose(Double.parseDouble(f[4]));
          stock.setVolume(Long.parseLong(f[5]));
          stockData.add(stock);
        } catch (IllegalArgumentException e) {
          // skip a malformed row rather than discarding the whole file
        }
      }
    } catch (IOException e) {
      System.err.println("Could not read " + file + ": " + e.getMessage());
    }
    return stockData;
  }

  /**
   * Prints the contents of a CSV file.
   *
   * @param csvFilePath the path to the CSV file
   */
  @Override
  public void readDataFromCSV(String csvFilePath) {
    try (BufferedReader br = new BufferedReader(new FileReader(csvFilePath,
            StandardCharsets.UTF_8))) {
      String line;
      while ((line = br.readLine()) != null) {
        System.out.println(line);
      }
    } catch (IOException e) {
      System.err.println("Could not read " + csvFilePath + ": " + e.getMessage());
    }
  }

  /**
   * Returns the closing price of a stock on a specific trading day.
   *
   * @param stockSymbol the stock symbol
   * @param date        the date (YYYY-MM-DD)
   * @return the closing price
   * @throws IllegalArgumentException if the date is malformed or has no price data
   */
  @Override
  public double getStockPrice(String stockSymbol, String date) {
    return MarketDates.onDate(fetchStockData(stockSymbol), MarketDates.parse(date))
            .map(Stock::getClose)
            .orElseThrow(() -> new IllegalArgumentException(
                    "No price for " + stockSymbol + " on " + date + "."));
  }
}
