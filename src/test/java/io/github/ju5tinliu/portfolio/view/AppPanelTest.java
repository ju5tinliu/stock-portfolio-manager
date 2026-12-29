package io.github.ju5tinliu.portfolio.view;

import org.junit.Test;

import java.awt.Component;
import java.awt.Container;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.IntConsumer;

import javax.swing.JButton;
import javax.swing.JComboBox;

import static org.junit.Assert.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;

/**
 * Tests for {@link AppPanel}. Runs without a display: the panel is built but never shown.
 */
public class AppPanelTest {

  private static List<JButton> buttons(Container container) {
    List<JButton> found = new ArrayList<>();
    for (Component c : container.getComponents()) {
      if (c instanceof JButton) {
        found.add((JButton) c);
      } else if (c instanceof Container && !(c instanceof JComboBox)
              && !(c instanceof javax.swing.JScrollPane)) {
        found.addAll(buttons((Container) c));
      }
    }
    return found;
  }

  @Test
  public void eachButtonSendsItsMenuNumber() {
    IntConsumer onChoice = mock(IntConsumer.class);
    List<JButton> buttons = buttons(new AppPanel(onChoice));
    assertEquals(AppPanel.LABELS.length, buttons.size());
    for (int i = 0; i < buttons.size(); i++) {
      assertEquals(AppPanel.LABELS[i], buttons.get(i).getText());
      buttons.get(i).doClick();
      verify(onChoice).accept(AppPanel.CHOICES[i]);
    }
    verifyNoMoreInteractions(onChoice);
  }

  @Test
  public void hasOrdersPanel() {
    org.junit.Assert.assertNotNull(new AppPanel(choice -> { }).getOrdersPanel());
  }

  @Test
  public void portfolioListCanBeReplaced() {
    AppPanel panel = new AppPanel(choice -> { });
    panel.setPortfolioNames(Arrays.asList("A", "B"));
    panel.setPortfolioNames(Arrays.asList("C"));
    assertEquals(Arrays.asList("C"), panel.getPortfolioNames());
  }
}
