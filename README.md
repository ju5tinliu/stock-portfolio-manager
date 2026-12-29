# Stock Portfolio Manager

[![CI](https://github.com/ju5tinliu/stock-portfolio-manager/actions/workflows/ci.yml/badge.svg)](https://github.com/ju5tinliu/stock-portfolio-manager/actions/workflows/ci.yml)

A Java desktop app for building and analyzing stock portfolios and paper trading. It uses daily price
history from the [Alpha Vantage](https://www.alphavantage.co/) API and live quotes from the
[Finnhub](https://finnhub.io/) API. It has a Swing GUI and a text-based console mode,
and is structured with the Model-View-Controller (MVC) pattern: both interfaces share one controller.

Built as the final project for an Object-Oriented Design course.

![GUI screenshot](res/GUI.png)

## Features

- **Portfolios**: create multiple portfolios, buy or sell any stock on specific dates, and save them
  (with their full trade history) to XML so they persist between runs
- **Portfolio value**: value of a portfolio on any date (weekends and holidays use the last close)
- **Composition and distribution**: which stocks a portfolio held on a date, and how its value
  is split across them
- **Rebalancing**: adjust holdings to match target percentage weights on a given date
- **Stock analysis**: gain/loss over a date range, x-day moving average, and moving-average
  crossovers (buy/sell signals)
- **Performance chart**: a text bar chart of portfolio value over time
- **Live quotes**: current price, change, and the day's open, high and low for one or more
  tickers at once
- **Symbol search**: look up any of the US-listed securities Finnhub supports (about 31,000,
  including 18,000+ common stocks) by ticker or company name. The list is downloaded once and
  reused for a week.
- **Paper trading**: a simulated account that starts with $100,000. Place **market**, **limit** and
  **stop-loss** orders on live prices. Market orders fill at once; limit and stop-loss orders are
  checked every second by a background service and fill when the price reaches them. Cash for
  open buy orders and shares for open sell orders are set aside, so two orders can't spend the
  same money. The account and orders are saved to `trading/paper-account.xml`.
- **Rate limiting**: requests are spaced to stay within Finnhub's 60 calls a minute (the free
  plan's limit). Set `FINNHUB_CALLS_PER_MINUTE` if your plan allows more.
- **Quote cache and API usage**: recent quotes are reused for a few seconds instead of calling the
  API again. The app counts every request and times every order, so *View API and Order Stats*
  shows exactly how many calls the cache saved and how fast orders executed.
- **Data caching**: price data is cached to CSV for a day to stay within the API's rate limits;
  API errors (such as hitting the rate limit) are never saved as price data

## Getting started

### Requirements

- Java 17 or newer
- [Maven](https://maven.apache.org/) (or open the project in IntelliJ IDEA, which bundles it)
- A free Alpha Vantage API key, for price history: <https://www.alphavantage.co/support/#api-key>
- A free Finnhub API key, for live quotes and symbol search: <https://finnhub.io/register>

### Set your API keys

The keys are read from environment variables and are never stored in the code:

```bash
export ALPHAVANTAGE_API_KEY=your_alpha_vantage_key
export FINNHUB_API_KEY=your_finnhub_key
```

Without an Alpha Vantage key, the app can't download new prices and only works with data it
cached earlier. Without a Finnhub key, everything except live quotes and symbol search still works.

Quotes are cached for 5 seconds by default. Set `QUOTE_CACHE_TTL_SECONDS` to change that (`0`
turns the cache off).

The free Alpha Vantage plan returns about the last 100 trading days for each stock, so dates further
back have no price data.

### Build and run

```bash
mvn package
java -jar target/stock-portfolio-manager.jar          # GUI
java -jar target/stock-portfolio-manager.jar -text    # console mode
```

`mvn verify` runs the tests, writes a coverage report to `target/site/jacoco/index.html`, and
fails if line coverage drops below 85%.

Saved portfolios go in a `portfolios/` folder, the paper account in `trading/`, cached prices in
`data_<SYMBOL>.csv` files and the symbol list in `symbols_US.tsv`, all in the folder you run the app
from. To reset the paper account, delete `trading/paper-account.xml`.

### Run with Docker

The image builds and tests the project, then runs the console interface (containers have no
display for the GUI):

```bash
docker build -t stock-portfolio-manager .
docker run -it --rm -e ALPHAVANTAGE_API_KEY -e FINNHUB_API_KEY \
  -v "$PWD/portfolios:/app/portfolios" -v "$PWD/trading:/app/trading" stock-portfolio-manager
```

## Measured performance

From a live run on December 29, 2026 (after market close, so prices were the day's last trade),
with open orders on 7 stocks and the background service checking every second for 2.5 minutes.
These numbers come from the app's *View API and Order Stats* screen:

| What | Result |
|---|---|
| Price requests (background checks, order placing, quote and account screens) | 592 |
| Finnhub API calls actually made | 120 |
| **API calls saved by the 5-second quote cache** | **79.7%** |
| Market order, placed to filled (includes fetching the price) | median 23 ms, max 221 ms (first call, includes connection setup) |
| Limit/stop order, qualifying price received to filled | median 0.02 ms |
| One background check of all open orders (includes API calls) | median 0.41 ms, 95th percentile 109 ms, max 245 ms |
| Rate-limit waits | 0 (48 calls a minute, under the 60 allowed) |

Because the service checks every second and a check takes at most about a quarter of a second, a
limit or stop-loss order fills within about 1.25 seconds of its price showing up in Finnhub's
quotes. The quote cache is a trade-off: a price can be up to 5 seconds old. Lower
`QUOTE_CACHE_TTL_SECONDS` for fresher prices at the cost of more API calls.

## Project structure

```
src/
  StockTradingAppGUI.java     App entry point: opens the GUI, or the console with -text
  model/                      Stock, Portfolio, PortfolioRebalancer, date and price helpers
  market/                     Live data: Finnhub client, rate limiter, quote cache, symbol list,
                              JSON reader
  trading/                    Paper account, orders, order engine, background order service,
                              latency tracking, saving to XML
  view/                       Console view, dialog view, the GUI window panel and orders panel
  controller/commands/        MainController (menu logic shared by both interfaces), GUI
                              controller, Alpha Vantage, stock and portfolio controllers
test/                         JUnit 4 + Mockito tests and a fake price source
.github/workflows/ci.yml      GitHub Actions: build and test in Docker, then build the image
res/                          Original design notes, class diagram and setup guide
```

The design write-up is in [`res/DESIGN-README.txt`](res/DESIGN-README.txt) and the class
diagram is in [`res/diagram.png`](res/diagram.png).

## Tests

The 235 tests run against the real classes, with no network access and no changes to your saved
portfolios:

- Prices come from an in-memory fake (`test/controller/commands/FakeMarketData.java`), and the
  Alpha Vantage and Finnhub requests are replaced with stubs, so tests never call an API.
- The quote cache is tested with a clock the test controls, including a simulated polling workload
  (20 tickers checked every second for a minute: with the 5-second cache, 240 of 1,200 requests
  reach the API, 80% fewer) and 8 threads asking for the same ticker at once (one API call).
- The order engine is tested for each order type's trigger, cash and share reservations,
  rejections, cancelling, one price lookup per stock per check, and 600 orders and checks running
  on 8 threads at once with the account still adding up. The rate limiter is tested with a fake
  clock.
- Mockito stands in for the user in the menu tests (scripted answers to prompts) and checks how
  classes call each other, such as the rebalancer selling before it buys.
- File tests use temporary folders.
- GUI tests build the window panel without showing it, so they also run on servers with no display.

Line coverage is about 92% (JaCoCo). The parts not covered are the real HTTP requests and the
few lines that open the window.

## Continuous integration

Every push and pull request runs [GitHub Actions](.github/workflows/ci.yml):

1. **Build and test**: runs `mvn verify` inside the `maven:3.9-eclipse-temurin-17` Docker image,
   posts the coverage percentage on the run's summary page, and uploads the full report.
2. **Docker image**: builds the image from the `Dockerfile` and checks the app starts and exits
   cleanly.
