package io.github.ju5tinliu.portfolio.controller;

import java.util.List;

import io.github.ju5tinliu.portfolio.view.DialogView;
import io.github.ju5tinliu.portfolio.view.InputCancelledException;

/**
 * Runs GUI button clicks through the shared {@link MainController}, using dialogs for input
 * and output. Invalid input is shown as an error message; cancelling a dialog quietly stops
 * the action.
 */
public class GuiController {

  private final MainController controller;
  private final DialogView view;
  private final Runnable exitAction;

  /**
   * Creates the GUI controller.
   *
   * @param controller the shared menu logic, created with {@code view} as its view
   * @param view       the dialog view
   * @param exitAction what to do after the user chooses Exit (e.g. close the window)
   */
  public GuiController(MainController controller, DialogView view, Runnable exitAction) {
    this.controller = controller;
    this.view = view;
    this.exitAction = exitAction;
  }

  /**
   * Loads saved portfolios and shows any startup messages.
   */
  public void start() {
    controller.initialize();
    view.flush();
  }

  /**
   * Handles a button click.
   *
   * @param choice the menu number of the clicked button
   */
  public void onChoice(int choice) {
    boolean keepRunning = true;
    try {
      keepRunning = controller.handleChoice(choice);
    } catch (InputCancelledException e) {
      view.discard();
      return;
    } catch (IllegalArgumentException e) {
      view.displayMessage("Error: " + e.getMessage());
    }
    view.flush();
    if (!keepRunning) {
      exitAction.run();
    }
  }

  /**
   * Returns the names of the loaded portfolios.
   *
   * @return portfolio names in alphabetical order
   */
  public List<String> getPortfolioNames() {
    return controller.getPortfolioNames();
  }
}
