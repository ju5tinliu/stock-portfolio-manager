# Stock Portfolio Manager

[![CI](https://github.com/ju5tinliu/stock-portfolio-manager/actions/workflows/ci.yml/badge.svg)](https://github.com/ju5tinliu/stock-portfolio-manager/actions/workflows/ci.yml)
![Java 17+](https://img.shields.io/badge/Java-17%2B-blue)

A Java desktop application for paper trading and portfolio analysis. It uses live quotes from
[Finnhub](https://finnhub.io/) and daily price history from [Alpha Vantage](https://www.alphavantage.co/).
It can be used from a clean, modern Swing desktop window or from the console.

![Account page with the value chart, holdings and recent orders](docs/screenshot.png)

![Stock page with key statistics, your position and the order ticket](docs/stock-page.png)

## Highlights

- **Paper trading:** market, limit and stop-loss orders execute against live prices. A
  background service checks open orders every second.
- **Fast:** in a measured live run, market orders took 23 ms (median) from being placed to
  being filled.
- **79.7% fewer API calls:** a thread-safe quote cache with call counting, plus a rate limiter
  that keeps the app inside Finnhub's 60-calls-a-minute limit.
- **Every US-listed ticker:** search about 31,000 securities by ticker or company name.
- **Polished desktop app:** an account page with a scrubbable value chart, stock pages with an
  order ticket, sparklines, and search as you type.
- **Well tested:** 262 JUnit and Mockito tests, 91% line coverage enforced by JaCoCo, and a
  Dockerized GitHub Actions pipeline.

## Features

### Desktop app
- **Account page:** total value, today's change, and a value chart for 1D, 1W, 1M, 1Y or all
  time. Move the mouse over the chart to see the value at any point.
- **Stocks list:** each holding with a sparkline of its recent prices and a green or red price
  tag.
- **Stock pages:** the live price with a chart against the previous close, key statistics, your
  position and returns.
- **Order ticket:** buy or sell with market, limit or stop-loss orders. It shows the estimated
  cost and checks buying power and shares before you review and submit the order.
- **Recent activity:** your orders, newest first, with a Cancel link on pending ones.
- **Search:** type a ticker or company name to see matching stocks.
- **Tools menu:** portfolio analysis, rebalancing, moving averages and the API stats screen.

Prices refresh every 5 seconds. Finnhub's free plan has no intraday history, so charts fill in
from the quotes the app fetches while it runs, and the account's value history is saved between
runs.

### Paper trading
- A simulated account that starts with $100,000. It is saved between runs.
- **Market** orders fill at the current price. **Limit** orders buy at or below, or sell at or
  above, a price you choose. **Stop-loss** orders sell when the price falls to a level you set.
- Cash for open buy orders and shares for open sell orders are set aside, so two orders can never
  spend the same money or sell the same shares.
- The account view shows your positions at live prices, along with unrealized and realized gains.

### Market data
- Live quotes for one or more tickers: price, change, and the day's open, high and low.
- Symbol search by ticker or company name. The symbol list is downloaded once and then reused
  for a week.
- Gain/loss over a date range, x-day moving average, and moving-average crossovers.

### Portfolios
- Several portfolios, each with a full, dated trade history, saved as XML.
- Value, composition and value distribution on any date. Weekends and holidays use the last
  close.
- Rebalancing to target weights, and a text chart of performance over time.

## Architecture

```mermaid
flowchart LR
  subgraph UI
    GUI[Swing window<br/>HomeView, StockView, TradeTicket]
    CLI[Console<br/>ConsoleView]
  end
  GUI --> DC[DashboardController<br/>account value, charts, orders]
  GUI -->|Tools menu| MC[MainController<br/>menu logic shared by both]
  CLI --> MC
  DC --> OE
  DC --> QC
  MC --> PC[Portfolio and stock controllers]
  MC --> OE[OrderEngine]
  PC --> AV[Alpha Vantage client<br/>daily prices, CSV cache]
  OS[OrderService<br/>background thread, every 1 s] --> OE
  OE --> QC[CachingQuoteProvider<br/>5 s cache, call counts]
  MC --> QC
  QC --> FH[FinnhubClient<br/>rate limiter]
  OE --> TS[(trading/paper-account.xml)]
  PC --> PS[(portfolios/*.xml)]
```

| Package | Responsibility |
|---|---|
| `app` | Entry point: opens the window, or the console with `-text` |
| `controller` | Menu logic shared by both interfaces, the desktop dashboard, and the portfolio, stock and Alpha Vantage controllers |
| `model` | Stocks, portfolios with their trade history, and rebalancing |
| `market` | Finnhub client, rate limiter, quote cache, symbol directory, price history, and a small JSON reader |
| `trading` | Paper account, orders, order engine, background order service, account valuation, value history, latency tracking, and XML storage |
| `view` | Console view, dialog-based view, and the Swing pages: top bar, account page, stock page, order ticket and chart |

### Design notes
- **Thread safety:** the order engine is used by the window and the background service at the
  same time. Prices are fetched outside the engine's lock, so a slow API call never blocks the
  interface. Each order's state is an immutable record, so it is safe to pass between threads.
- **One request per stock:** a background check fetches each stock's price once, however many
  orders it has. When several threads ask the cache for the same stock at once, they share one
  API call.
- **No hidden dependencies:** every class receives its collaborators through its constructor,
  so tests can swap in fakes for the network, the clock and the file system.

## Getting started

### Requirements
- Java 17 or newer
- [Maven](https://maven.apache.org/) 3.9+ (IntelliJ IDEA includes one)
- Free API keys from [Finnhub](https://finnhub.io/register) (live quotes) and
  [Alpha Vantage](https://www.alphavantage.co/support/#api-key) (price history)

### Configure

API keys are read from environment variables and are never stored in the code:

```bash
export FINNHUB_API_KEY=your_finnhub_key
export ALPHAVANTAGE_API_KEY=your_alpha_vantage_key
```

| Variable | Purpose | Default |
|---|---|---|
| `FINNHUB_API_KEY` | Live quotes, symbol search and paper trading | none |
| `ALPHAVANTAGE_API_KEY` | Daily price history for portfolio analysis | none |
| `QUOTE_CACHE_TTL_SECONDS` | How long a quote is reused (`0` turns the cache off) | `5` |
| `FINNHUB_CALLS_PER_MINUTE` | Your Finnhub plan's rate limit | `60` |

Each key only enables its own features. The free Alpha Vantage plan covers about the last 100
trading days.

### Build and run

```bash
mvn package
java -jar target/stock-portfolio-manager.jar          # desktop window
java -jar target/stock-portfolio-manager.jar -text    # console
```

Data is stored in the folder you run the app from:

- `portfolios/`: your portfolios
- `trading/paper-account.xml`: the paper account. Delete it to reset the account.
- `trading/equity-history.csv`: the account's value over time, used by the chart
- `data_<SYMBOL>.csv`: cached price history
- `symbols_US.tsv`: the cached symbol list

### Docker

The image builds and tests the project, then runs the console version, since containers have no
display:

```bash
docker build -t stock-portfolio-manager .
docker run -it --rm -e FINNHUB_API_KEY -e ALPHAVANTAGE_API_KEY \
  -v "$PWD/portfolios:/app/portfolios" -v "$PWD/trading:/app/trading" stock-portfolio-manager
```

## Measured performance

These numbers come from a live run on December 29, 2026, as reported by the app's *API and order
stats* screen. The market was closed, so prices were the day's last trades. There were open
orders on 7 stocks, and the background service checked them every second for 2.5 minutes.

| Metric | Result |
|---|---|
| Price requests (background checks, orders, quote and account screens) | 592 |
| Finnhub API calls made | 120 |
| **API calls saved by the quote cache** | **79.7%** |
| Market order, placed to filled (includes the price lookup) | median 23 ms, max 221 ms (first call, includes connection setup) |
| Limit/stop order, qualifying price received to filled | median 0.02 ms |
| Background check of all open orders (includes API calls) | median 0.41 ms, 95th percentile 109 ms |
| Rate-limit waits | 0 (48 calls a minute, under the limit of 60) |

A limit or stop-loss order fills within about 1.25 seconds of its price appearing in Finnhub's
quotes: up to the 1-second check interval plus the check itself. The cache trades freshness for
fewer calls, because a price can be up to 5 seconds old. Lower `QUOTE_CACHE_TTL_SECONDS` to get
fresher prices at the cost of more API calls.

## Testing

```bash
mvn verify    # runs the tests, writes target/site/jacoco/index.html, and fails below 85% line coverage
```

- Tests run against the real classes, without network access. Fakes and stubs stand in for
  Finnhub, Alpha Vantage, the clock and the user's input.
- The order engine tests cover every order type's trigger, cash and share reservations,
  rejections, cancelling, and 600 orders and checks running on 8 threads at once.
- The quote cache tests cover expiry, failures, 8 threads asking for the same stock at once (one
  API call), and a simulated polling workload: 20 tickers checked every second for a minute,
  where 240 of 1,200 requests reach the API.
- The Swing pages are built and painted without being shown, so the GUI tests (chart scrubbing,
  the order ticket's review step, search results, cancel links) also run on build servers that
  have no display.

## Continuous integration

Every push and pull request runs [GitHub Actions](.github/workflows/ci.yml):

1. **Build and test:** `mvn verify` runs in the `maven:3.9-eclipse-temurin-17` container. The
   coverage percentage is posted to the run summary, and the full report is uploaded.
2. **Docker image:** builds the image, then checks that the app starts and exits cleanly.

## Background

This project started as the final project for an object-oriented design course. Since then, it
has been extended with live market data, paper trading, the quote cache and rate limiter, and the
test and CI tooling.
