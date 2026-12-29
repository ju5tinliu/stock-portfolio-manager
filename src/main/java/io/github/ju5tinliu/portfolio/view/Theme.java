package io.github.ju5tinliu.portfolio.view;

import java.awt.Color;
import java.awt.Font;
import java.util.Locale;
import java.util.Set;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.UIManager;

/** Colors, type sizes and component styles shared by the desktop window. */
public final class Theme {

  public static final Color BACKGROUND = Color.WHITE;
  public static final Color TEXT = new Color(0x111111);
  public static final Color MUTED = new Color(0x6E7781);
  public static final Color BORDER = new Color(0xE6E8EB);
  public static final Color GAIN = new Color(0x0DAE5C);
  public static final Color LOSS = new Color(0xF0503C);

  private static final Set<String> COMMON_WORDS =
      Set.of("INC", "CO", "THE", "AND", "OF", "NEW");

  private Theme() {
  }

  /** Applies the window-wide look. Call before any component is created. */
  public static void install() {
    UIManager.put("Panel.background", BACKGROUND);
    UIManager.put("Component.arc", 12);
    UIManager.put("Button.arc", 999);
    UIManager.put("TextComponent.arc", 999);
    UIManager.put("Component.focusWidth", 0);
    UIManager.put("Component.innerFocusWidth", 0);
    UIManager.put("ScrollBar.thumbArc", 999);
    UIManager.put("ScrollBar.width", 8);
    UIManager.put("ScrollPane.border", BorderFactory.createEmptyBorder());
    UIManager.put("Component.focusColor", GAIN);
    UIManager.put("Component.focusedBorderColor", GAIN);
  }

  /** Green for gains and zero, red for losses. */
  public static Color trend(double change) {
    return change < 0 ? LOSS : GAIN;
  }

  public static JLabel label(String text, float size, int style, Color color) {
    JLabel label = new JLabel(text);
    label.setFont(baseFont().deriveFont(style, size));
    label.setForeground(color);
    return label;
  }

  public static Font baseFont() {
    Font font = UIManager.getFont("defaultFont");
    if (font == null) {
      font = UIManager.getFont("Label.font");
    }
    return font != null ? font : new Font(Font.SANS_SERIF, Font.PLAIN, 13);
  }

  /** A rounded, filled button in the given color with white bold text. */
  public static JButton pillButton(String text, Color color) {
    JButton button = new JButton(text);
    button.putClientProperty("FlatLaf.style", "arc:999; borderWidth:0; focusWidth:0;"
        + " font:bold +1; margin:10,24,10,24");
    button.setBackground(color);
    button.setForeground(Color.WHITE);
    return button;
  }

  /** A text-only button, used for links and tabs. */
  public static JButton linkButton(String text) {
    JButton button = new JButton(text);
    button.putClientProperty("JButton.buttonType", "borderless");
    button.setFont(baseFont().deriveFont(Font.BOLD));
    button.setForeground(TEXT);
    return button;
  }

  /** "+$1,234.56 (+1.23%)" with the sign shown for gains too. */
  public static String change(double dollars, double percent) {
    String sign = dollars < 0 ? "-" : "+";
    return String.format(Locale.US, "%s$%,.2f (%s%.2f%%)", sign, Math.abs(dollars), sign,
        Math.abs(percent));
  }

  /**
   * "APPLE INC" becomes "Apple Inc". Short words and words without vowels, which are usually
   * abbreviations such as "ETF" or "SPDR", stay as they are.
   */
  public static String companyName(String name) {
    StringBuilder out = new StringBuilder();
    for (String word : name.trim().split("\\s+")) {
      if (out.length() > 0) {
        out.append(' ');
      }
      boolean acronym = (word.length() <= 3 && !COMMON_WORDS.contains(word))
          || !word.matches(".*[AEIOUY].*");
      out.append(acronym || word.isEmpty() ? word
          : word.charAt(0) + word.substring(1).toLowerCase(Locale.ROOT));
    }
    return out.toString();
  }
}
