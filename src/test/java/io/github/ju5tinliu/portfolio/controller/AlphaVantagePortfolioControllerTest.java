package io.github.ju5tinliu.portfolio.controller;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import io.github.ju5tinliu.portfolio.controller.AlphaVantageControllerImpl;
import io.github.ju5tinliu.portfolio.model.Stock;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

/**
 * Tests for {@link AlphaVantageControllerImpl}, with the network download replaced by a fake.
 */
public class AlphaVantagePortfolioControllerTest {

  private static final String CSV = "timestamp,open,high,low,close,volume\n"
          + "2024-01-03,101.0,103.0,100.0,102.0,5000000000\n"
          + "2024-01-02,99.0,101.5,98.0,100.5,1200\n";
  private static final String RATE_LIMIT = "{\n  \"Information\": \"Thank you for using Alpha"
          + " Vantage! Our standard API rate limit is 25 requests per day.\"\n}";

  @Rule
  public TemporaryFolder tmp = new TemporaryFolder();

  private List<String> downloads;
  private String response;
  private AlphaVantageControllerImpl api;

  @Before
  public void setUp() {
    downloads = new ArrayList<>();
    response = CSV;
    api = new AlphaVantageControllerImpl(tmp.getRoot(), symbol -> {
      downloads.add(symbol);
      if (response == null) {
        throw new IOException("network down");
      }
      return response;
    });
  }

  private File cacheFile(String symbol) {
    return new File(tmp.getRoot(), "data_" + symbol + ".csv");
  }

  @Test
  public void fetchDownloadsParsesAndCaches() {
    List<Stock> data = api.fetchStockData("aapl");
    assertEquals(2, data.size());
    Stock first = data.get(0);
    assertEquals("AAPL", first.getSymbol());
    assertEquals("2024-01-03", first.getTimestamp());
    assertEquals(101.0, first.getOpen(), 0.001);
    assertEquals(103.0, first.getHigh(), 0.001);
    assertEquals(100.0, first.getLow(), 0.001);
    assertEquals(102.0, first.getClose(), 0.001);
    assertEquals(5_000_000_000L, first.getVolume());
    assertTrue(cacheFile("AAPL").isFile());
  }

  @Test
  public void freshCacheAvoidsSecondDownload() {
    api.fetchStockData("AAPL");
    api.fetchStockData("AAPL");
    assertEquals(1, downloads.size());
  }

  @Test
  public void staleCacheIsRefreshed() throws IOException {
    api.fetchStockData("AAPL");
    assertTrue(cacheFile("AAPL").setLastModified(System.currentTimeMillis() - 2L * 86_400_000));
    api.fetchStockData("AAPL");
    assertEquals(2, downloads.size());
  }

  @Test
  public void apiErrorIsNotCached() {
    response = RATE_LIMIT;
    assertTrue(api.fetchStockData("AAPL").isEmpty());
    assertFalse(cacheFile("AAPL").exists());
  }

  @Test
  public void apiErrorKeepsOlderCachedData() throws IOException {
    api.fetchStockData("AAPL");
    assertTrue(cacheFile("AAPL").setLastModified(System.currentTimeMillis() - 2L * 86_400_000));
    response = RATE_LIMIT;
    assertEquals(2, api.fetchStockData("AAPL").size());
    assertEquals(CSV, Files.readString(cacheFile("AAPL").toPath(), StandardCharsets.UTF_8));
  }

  @Test
  public void networkFailureWithoutCacheGivesNoData() {
    response = null;
    assertTrue(api.fetchStockData("AAPL").isEmpty());
  }

  @Test
  public void fetchAndStoreReportsApiError() {
    response = RATE_LIMIT;
    try {
      api.fetchAndStoreData("AAPL", cacheFile("AAPL").getPath());
      fail("Expected IOException");
    } catch (IOException e) {
      assertTrue(e.getMessage().contains("rate limit"));
    }
  }

  @Test(expected = IOException.class)
  public void fetchAndStoreRequiresPath() throws IOException {
    api.fetchAndStoreData("AAPL", "");
  }

  @Test(expected = IllegalArgumentException.class)
  public void fetchRejectsInvalidSymbol() {
    api.fetchStockData("");
  }

  @Test
  public void malformedRowsAreSkipped() throws IOException {
    response = CSV + "garbage,row\n2024-01-01,x,1,1,1,1\n";
    assertEquals(2, api.fetchStockData("AAPL").size());
  }

  @Test
  public void isDataUpToDateChecksAge() throws IOException {
    File file = tmp.newFile("data_X.csv");
    assertTrue(api.isDataUpToDate(file.getPath()));
    assertTrue(file.setLastModified(System.currentTimeMillis() - 2L * 86_400_000));
    assertFalse(api.isDataUpToDate(file.getPath()));
    assertFalse(api.isDataUpToDate(new File(tmp.getRoot(), "missing.csv").getPath()));
  }

  @Test
  public void getStockPriceReturnsCloseOnDate() {
    assertEquals(100.5, api.getStockPrice("AAPL", "2024-01-02"), 0.001);
  }

  @Test(expected = IllegalArgumentException.class)
  public void getStockPriceFailsForDayWithoutData() {
    api.getStockPrice("AAPL", "2024-01-06");
  }

  @Test
  public void downloaderIsCalledOncePerSymbolWhileCacheIsFresh() throws IOException {
    AlphaVantageControllerImpl.CsvDownloader downloader =
            mock(AlphaVantageControllerImpl.CsvDownloader.class);
    when(downloader.download("AAPL")).thenReturn(CSV);
    AlphaVantageControllerImpl cached = new AlphaVantageControllerImpl(tmp.newFolder(),
            downloader);
    for (int i = 0; i < 5; i++) {
      cached.fetchStockData("AAPL");
    }
    verify(downloader, times(1)).download("AAPL");
    verifyNoMoreInteractions(downloader);
  }

  @Test(expected = IllegalArgumentException.class)
  public void constructorRequiresDownloader() {
    new AlphaVantageControllerImpl(tmp.getRoot(), null);
  }
}
