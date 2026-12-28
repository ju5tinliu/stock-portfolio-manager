# Stock Portfolio Manager

A Java desktop app for building and analyzing stock portfolios. It uses real market data from the
[Alpha Vantage](https://www.alphavantage.co/) API. It has a Swing GUI and a text-based console mode,
and is structured with the Model-View-Controller (MVC) pattern.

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
- **Data caching**: price data is cached to CSV for a day to stay within the API's rate limits;
  API errors (such as hitting the rate limit) are never saved as price data

## Getting started

### Requirements

- Java 17 or newer
- [Maven](https://maven.apache.org/) (or open the project in IntelliJ IDEA, which bundles it)
- A free Alpha Vantage API key: <https://www.alphavantage.co/support/#api-key>

### Set your API key

The key is read from the `ALPHAVANTAGE_API_KEY` environment variable and is never stored in the code:

```bash
export ALPHAVANTAGE_API_KEY=your_key_here
```

Without a key, the app can't download new prices and only works with data it cached earlier.

The free Alpha Vantage plan returns about the last 100 trading days for each stock, so dates further
back have no price data.

### Build and run

```bash
mvn package
java -jar target/stock-portfolio-manager.jar          # GUI
java -jar target/stock-portfolio-manager.jar -text    # console mode
```

Run the tests with `mvn test`.

Saved portfolios go in a `portfolios/` folder and cached prices in `data_<SYMBOL>.csv` files, both
in the folder you run the app from.

## Project structure

```
src/
  StockTradingAppGUI.java     Swing GUI and app entry point
  model/                      Stock, Portfolio, PortfolioRebalancer and their interfaces
  view/                       Console view
  controller/commands/        Alpha Vantage, stock and portfolio controllers, console MainController
test/                         JUnit 4 tests and a fake price source
res/                          Original design notes, class diagram and setup guide
```

The design write-up is in [`res/DESIGN-README.txt`](res/DESIGN-README.txt) and the class
diagram is in [`res/diagram.png`](res/diagram.png).

## Tests

The test suite runs against the real model and controller classes. Price data comes from a fake
in-memory source (`test/controller/commands/FakeMarketData.java`), and file tests use temporary
folders, so tests never call the API or touch your saved portfolios.
