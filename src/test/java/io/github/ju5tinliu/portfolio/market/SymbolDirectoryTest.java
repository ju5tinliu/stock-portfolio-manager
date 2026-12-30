package io.github.ju5tinliu.portfolio.market;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public class SymbolDirectoryTest {

  private static final String LIST = "["
          + "{\"symbol\":\"AAPL\",\"description\":\"APPLE INC\",\"type\":\"Common Stock\"},"
          + "{\"symbol\":\"AAP\",\"description\":\"ADVANCE\\tAUTO\\nPARTS\","
          + "\"type\":\"Common Stock\"},"
          + "{\"symbol\":\"SPY\",\"description\":\"SPDR S&P 500 ETF TRUST\",\"type\":\"ETP\"},"
          + "{\"symbol\":\"brk.b\",\"description\":\"BERKSHIRE HATHAWAY INC-CL B\"},"
          + "{\"symbol\":\"\",\"description\":\"skipped\"},"
          + "\"not an object\"]";

  @Rule
  public TemporaryFolder tmp = new TemporaryFolder();

  private TestClock clock;
  private File file;
  private String body;
  private boolean fail;
  private FinnhubClient client;

  @Before
  public void setUp() {
    clock = new TestClock(Instant.now());
    file = new File(tmp.getRoot(), "symbols_US.tsv");
    body = LIST;
    client = new FinnhubClient("k", uri -> {
      if (fail) {
        throw new IOException("offline");
      }
      assertEquals("/api/v1/stock/symbol", uri.getPath());
      assertTrue(uri.getQuery().startsWith("exchange=US"));
      return new FinnhubClient.Response(200, body);
    });
  }

  private SymbolDirectory directory() {
    return new SymbolDirectory(client, file, Duration.ofDays(7), clock);
  }

  private static List<String> symbols(List<SymbolDirectory.Listing> listings) {
    return listings.stream().map(SymbolDirectory.Listing::symbol).collect(Collectors.toList());
  }

  @Test
  public void downloadsOnceAndSavesTheList() throws IOException {
    SymbolDirectory dir = directory();
    assertEquals(4, dir.size());
    assertEquals(4, dir.size());
    assertEquals(1, client.getRequestCount());
    assertTrue(file.isFile());
    assertEquals(Optional.of(new SymbolDirectory.Listing("BRK.B",
            "BERKSHIRE HATHAWAY INC-CL B", "")), dir.find(" brk.b "));
    assertEquals("ADVANCE AUTO PARTS", dir.find("AAP").get().description());
    assertFalse(dir.find("ZZZZ").isPresent());

    // A new directory (next app start) reads the saved file instead of calling the API.
    SymbolDirectory again = directory();
    assertEquals(4, again.size());
    assertEquals(1, client.getRequestCount());
  }

  @Test
  public void longerQueriesPreferCompanyNames() throws IOException {
    body = "[{\"symbol\":\"APPLF\",\"description\":\"ALPHAPOLIS CO LTD\"},"
        + "{\"symbol\":\"AAPI\",\"description\":\"APPLE ISPORT GROUP INC\"},"
        + "{\"symbol\":\"AAPL\",\"description\":\"APPLE INC\"},"
        + "{\"symbol\":\"AMAT\",\"description\":\"APPLIED MATERIALS INC\"},"
        + "{\"symbol\":\"AAPX\",\"description\":\"T-REX 2X APPLE\"}]";
    SymbolDirectory dir = directory();
    // Four letters: names starting with the query (shortest first) beat the ticker prefix.
    assertEquals(List.of("AAPL", "AMAT", "AAPI", "APPLF", "AAPX"),
        symbols(dir.search("appl", 10)));
    assertEquals(List.of("AAPL", "AAPI", "AAPX"), symbols(dir.search("apple", 10)));
    // Three letters or fewer: tickers starting with the query still come first.
    assertEquals(List.of("APPLF", "AAPL", "AMAT", "AAPI", "AAPX"),
        symbols(dir.search("app", 10)));
  }

  @Test
  public void companySharesComeBeforeFunds() throws IOException {
    body = "[{\"symbol\":\"MSFC\",\"description\":\"2X MSFT ETF\",\"type\":\"ETP\"},"
        + "{\"symbol\":\"MSFFS\",\"description\":\"MASTERWORKS LLC\","
        + "\"type\":\"Common Stock\"},"
        + "{\"symbol\":\"MSFT\",\"description\":\"MICROSOFT CORP\",\"type\":\"Common Stock\"},"
        + "{\"symbol\":\"MSFX\",\"description\":\"MICROSOFT 2X\",\"type\":\"ETP\"}]";
    SymbolDirectory dir = directory();
    assertEquals(List.of("MSFT", "MSFFS", "MSFC", "MSFX"), symbols(dir.search("msf", 10)));
    assertEquals(List.of("MSFT", "MSFX"), symbols(dir.search("microsoft", 10)));
  }

  @Test
  public void searchRanksExactThenPrefixThenName() throws IOException {
    SymbolDirectory dir = directory();
    assertEquals(List.of("AAP", "AAPL"), symbols(dir.search("aap", 10)));
    assertEquals(List.of("AAP"), symbols(dir.search("AAP", 1)));
    assertEquals(List.of("SPY"), symbols(dir.search("s&p", 10)));
    // "B": BRK.B starts with it; the others only contain a B in their names.
    assertEquals(List.of("BRK.B"), symbols(dir.search("b", 1)));
    assertTrue(dir.search("  ", 10).isEmpty());
    assertTrue(dir.search("AAPL", 0).isEmpty());
  }

  @Test
  public void oldListIsRefreshed() throws IOException {
    directory().size();
    clock.advanceSeconds(Duration.ofDays(8).toSeconds());
    body = "[{\"symbol\":\"NEW\",\"description\":\"NEW CO\",\"type\":\"Common Stock\"}]";
    SymbolDirectory dir = directory();
    assertEquals(1, dir.size());
    assertEquals(2, client.getRequestCount());
  }

  @Test
  public void oldListIsUsedWhenRefreshFails() throws IOException {
    directory().size();
    clock.advanceSeconds(Duration.ofDays(8).toSeconds());
    fail = true;
    assertEquals(4, directory().size());
  }

  @Test
  public void noListAndNoConnectionIsAnError() {
    fail = true;
    try {
      directory().size();
      fail();
    } catch (IOException e) {
      assertEquals("offline", e.getMessage());
    }
  }

  @Test
  public void unexpectedOrEmptyResponsesAreErrors() {
    String[] bodies = {"{}", "[]"};
    String[] messages = {"Unexpected symbol list from Finnhub.",
                         "Finnhub returned an empty symbol list."};
    for (int i = 0; i < bodies.length; i++) {
      body = bodies[i];
      try {
        directory().size();
        fail();
      } catch (IOException e) {
        assertEquals(messages[i], e.getMessage());
      }
    }
  }

  @Test
  public void badLinesInSavedFileAreSkipped() throws IOException {
    Files.writeString(file.toPath(), "AAPL\tAPPLE INC\tCommon Stock\nbroken line\n\tx\ty\n");
    assertEquals(1, directory().size());
    assertEquals(0, client.getRequestCount());
  }

  @Test
  public void defaultConstructorUsesWorkingFolderFile() {
    new SymbolDirectory(client); // only builds; nothing is loaded until used
    assertEquals(0, client.getRequestCount());
  }
}
