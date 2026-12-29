package io.github.ju5tinliu.portfolio.view;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import java.awt.Color;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

import javax.swing.JButton;
import javax.swing.UIManager;

import org.junit.Test;

/** Tests for the shared theme helpers and the line chart. */
public class ThemeAndChartTest {

  @Test
  public void formatsChangesAndNames() {
    assertEquals("+$1,234.50 (+1.25%)", Theme.change(1234.5, 1.25));
    assertEquals("-$3.00 (-0.50%)", Theme.change(-3, -0.5));
    assertEquals("Apple Inc", Theme.companyName("APPLE INC"));
    assertEquals("SPDR S&P 500 ETF Trust", Theme.companyName("SPDR S&P 500 ETF TRUST"));
    assertEquals(Theme.GAIN, Theme.trend(0));
    assertEquals(Theme.LOSS, Theme.trend(-0.01));
  }

  @Test
  public void buildsStyledComponents() {
    Theme.install();
    assertEquals(Theme.BACKGROUND, UIManager.get("Panel.background"));
    JButton pill = Theme.pillButton("Go", Theme.GAIN);
    assertEquals(Theme.GAIN, pill.getBackground());
    assertEquals("borderless", Theme.linkButton("x").getClientProperty("JButton.buttonType"));
    assertEquals(20f, Theme.label("x", 20f, java.awt.Font.BOLD, Color.RED).getFont().getSize2D(),
        0);
    assertTrue(Theme.baseFont() != null);
  }

  @Test
  public void layoutScalesToFitIncludingBaseline() {
    double[][] points = LineChart.layout(new double[] {10, 20, 15}, 30, 106, 106);
    assertEquals(6, points[0][0], 1e-9);
    assertEquals(100, points[2][0], 1e-9);
    assertEquals(100, points[0][1], 1e-9); // lowest value at the bottom
    assertEquals(53, points[1][1], 1e-9);  // 20 is halfway between 10 and the 30 baseline
    double[][] flat = LineChart.layout(new double[] {5}, Double.NaN, 100, 80);
    assertEquals(50, flat[0][0], 1e-9);
    assertEquals(40, flat[0][1], 1e-9);
  }

  @Test
  public void mapsMouseToNearestPoint() {
    assertEquals(0, LineChart.indexAt(-50, 106, 3));
    assertEquals(1, LineChart.indexAt(53, 106, 3));
    assertEquals(2, LineChart.indexAt(500, 106, 3));
    assertEquals(0, LineChart.indexAt(10, 106, 1));
  }

  @Test
  public void paintsDataBaselineHoverAndEmptyState() {
    LineChart chart = new LineChart();
    chart.setSize(300, 120);
    chart.setOpaque(true);
    chart.setEmptyText("Nothing yet");
    paint(chart);

    List<Double> values = new ArrayList<>(List.of(1.0, 3.0, 2.0, 5.0));
    chart.setData(values, 2.5, Theme.GAIN);
    List<Integer> scrubbed = new ArrayList<>();
    chart.setScrubListener(scrubbed::add);
    chart.dispatchEvent(new MouseEvent(chart, MouseEvent.MOUSE_MOVED, 0, 0, 299, 10, 0, false));
    assertEquals(3, chart.getHover());
    BufferedImage image = paint(chart);
    assertNotEquals(Color.WHITE.getRGB(), image.getRGB(294, (int) Math.round(
        LineChart.layout(new double[] {1, 3, 2, 5}, 2.5, 300, 120)[3][1])));
    chart.dispatchEvent(new MouseEvent(chart, MouseEvent.MOUSE_EXITED, 0, 0, 0, 0, 0, false));
    assertEquals(List.of(3, -1), scrubbed);

    LineChart spark = LineChart.sparkline();
    spark.setSize(72, 28);
    spark.setData(values, Double.NaN, Theme.LOSS);
    spark.dispatchEvent(new MouseEvent(spark, MouseEvent.MOUSE_MOVED, 0, 0, 10, 10, 0, false));
    assertEquals(-1, spark.getHover()); // sparklines don't scrub
    paint(spark);
  }

  static BufferedImage paint(java.awt.Component c) {
    BufferedImage image = new BufferedImage(c.getWidth(), c.getHeight(),
        BufferedImage.TYPE_INT_RGB);
    java.awt.Graphics2D g = image.createGraphics();
    g.setColor(Color.WHITE);
    g.fillRect(0, 0, c.getWidth(), c.getHeight());
    c.printAll(g);
    g.dispose();
    return image;
  }
}
