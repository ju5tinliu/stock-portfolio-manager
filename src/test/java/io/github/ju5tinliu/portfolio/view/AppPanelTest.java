package io.github.ju5tinliu.portfolio.view;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;

import java.awt.Component;
import java.awt.Container;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.TreeSet;
import java.util.function.IntConsumer;

import javax.swing.JButton;
import javax.swing.JScrollBar;
import javax.swing.JTable;

import org.junit.Test;

/** Builds the main panel without showing it, so these tests run without a display. */
public class AppPanelTest {

  private static List<JButton> buttons(Container container) {
    List<JButton> found = new ArrayList<>();
    for (Component c : container.getComponents()) {
      if (c instanceof JButton) {
        found.add((JButton) c);
      } else if (c instanceof Container && !(c instanceof JScrollBar)
          && !(c instanceof JTable)) {
        found.addAll(buttons((Container) c));
      }
    }
    return found;
  }

  private static List<AppPanel.Action> actions() {
    List<AppPanel.Action> all = new ArrayList<>();
    AppPanel.SECTIONS.forEach(section -> all.addAll(section.actions()));
    return all;
  }

  @Test
  public void eachButtonSendsItsMenuNumber() {
    IntConsumer onChoice = mock(IntConsumer.class);
    List<JButton> buttons = buttons(new AppPanel(onChoice));
    List<AppPanel.Action> actions = actions();
    assertEquals(actions.size(), buttons.size());
    for (int i = 0; i < buttons.size(); i++) {
      assertEquals(actions.get(i).label(), buttons.get(i).getText());
      buttons.get(i).doClick();
      verify(onChoice).accept(actions.get(i).choice());
    }
    verifyNoMoreInteractions(onChoice);
  }

  @Test
  public void everyMenuOptionHasExactlyOneButton() {
    TreeSet<Integer> choices = new TreeSet<>();
    actions().forEach(a -> choices.add(a.choice()));
    assertEquals(actions().size(), choices.size());
    // 12 (the text bar chart) has no button: the console prints it, so it has no use in a window.
    TreeSet<Integer> expected = new TreeSet<>(Arrays.asList(0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10,
        11, 13, 14, 15, 16, 17, 18, 19, 20));
    assertEquals(expected, choices);
  }

  @Test
  public void showsStatusAndPortfolios() {
    AppPanel panel = new AppPanel(choice -> { });
    assertNotNull(panel.getOrdersPanel());
    panel.setStatus("Live prices from Finnhub");
    assertEquals("Live prices from Finnhub", panel.getStatus());
    panel.setPortfolioNames(Arrays.asList("A", "B"));
    panel.setPortfolioNames(Arrays.asList("C"));
    assertEquals(Arrays.asList("C"), panel.getPortfolioNames());
  }
}
