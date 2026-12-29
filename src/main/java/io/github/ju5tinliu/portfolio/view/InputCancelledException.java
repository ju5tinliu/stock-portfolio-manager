package io.github.ju5tinliu.portfolio.view;

/**
 * Thrown by a view when the user cancels an input prompt (for example, closes a dialog).
 * The current action is abandoned without an error message.
 */
public class InputCancelledException extends RuntimeException {

  /**
   * Creates the exception.
   */
  public InputCancelledException() {
    super("Input cancelled");
  }
}
