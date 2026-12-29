package io.github.ju5tinliu.portfolio.view;

import java.util.Scanner;

/** A text interface that prints to standard output and reads from standard input. */
public class ConsoleView implements IConsoleView {

  private final Scanner scanner;

  public ConsoleView() {
    this.scanner = new Scanner(System.in);
  }

  @Override
  public void displayMenu() {
    System.out.println("1. View Stock Gain/Loss");
    System.out.println("2. View x-Day Moving Average");
    System.out.println("3. View x-Day Crossovers");
    System.out.println("4. Create Portfolio");
    System.out.println("5. View Portfolio Value");
    System.out.println("6. Add Stock");
    System.out.println("7. Remove Stock");
    System.out.println("8. View Portfolio Value Distribution");
    System.out.println("9. Determine Portfolio Composition on Date");
    System.out.println("10. Rebalance Portfolio");
    System.out.println("11. Clear Portfolio");
    System.out.println("12. View Portfolio Performance Over Time");
    System.out.println("13. Reload Portfolios");
    System.out.println("14. Get Live Quotes");
    System.out.println("15. Search Symbols");
    System.out.println("16. View API and Order Stats");
    System.out.println("17. Place Order");
    System.out.println("18. View Orders");
    System.out.println("19. Cancel Order");
    System.out.println("20. View Paper Account");
    System.out.println("0. Exit");
    System.out.println("\n\nChanges are saved automatically.");
  }

  /** Prompts for a menu choice, repeating until the input is a whole number. */
  @Override
  public int getUserChoice() {
    int choice = -1;
    System.out.print("Enter your choice: ");
    while (true) {
      String input = scanner.nextLine();
      try {
        choice = Integer.parseInt(input);
        break;
      } catch (NumberFormatException e) {
        System.out.print("Invalid input. Please enter a number: ");
      }
    }
    return choice;
  }

  /** Prompts for a ticker, repeating until the input looks like one (e.g. AAPL, BRK.B). */
  @Override
  public String getInputSymbol(String prompt) {
    while (true) {
      System.out.print(prompt);
      String input = scanner.nextLine().trim();
      if (input.matches("[A-Za-z][A-Za-z0-9.\\-]{0,9}")) {
        return input.toUpperCase();
      }
      System.out.println("Invalid input. Enter a stock ticker such as AAPL or BRK.B.");
    }
  }

  @Override
  public String getInput(String prompt) {
    System.out.print(prompt);
    return scanner.nextLine();
  }

  @Override
  public void displayMessage(String message) {
    System.out.println(message);
  }

  @Override
  public void close() {
    scanner.close();
  }
}
