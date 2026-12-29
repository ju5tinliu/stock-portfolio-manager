package io.github.ju5tinliu.portfolio.view;

/**
 * The user interface the controller talks to, implemented by the console and by the GUI's
 * dialogs. Input methods may throw {@link InputCancelledException} if the user cancels.
 */
public interface IConsoleView {

  void displayMenu();

  int getUserChoice();

  /** Prompts for a stock ticker until a valid one is entered, and returns it in upper case. */
  String getInputSymbol(String prompt);

  String getInput(String prompt);

  void displayMessage(String message);

  /** Releases the view's resources, showing any messages it still holds. */
  void close();
}
