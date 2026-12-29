package io.github.ju5tinliu.portfolio.view;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Path2D;
import java.util.List;
import java.util.function.IntConsumer;

import javax.swing.JComponent;

/**
 * A minimal line chart: one line, an optional dotted reference line (such as the previous
 * close), and a scrub cursor that reports which point the mouse is over.
 */
public class LineChart extends JComponent {

  private static final int PAD = 6;

  private double[] values = new double[0];
  private double baseline = Double.NaN;
  private Color color = Theme.GAIN;
  private int hover = -1;
  private IntConsumer scrubListener = index -> { };
  private boolean interactive = true;
  private String emptyText = "";

  public LineChart() {
    setPreferredSize(new Dimension(640, 260));
    MouseAdapter mouse = new MouseAdapter() {
      @Override
      public void mouseMoved(MouseEvent e) {
        if (interactive && values.length > 0) {
          setHover(indexAt(e.getX(), getWidth(), values.length));
        }
      }

      @Override
      public void mouseExited(MouseEvent e) {
        setHover(-1);
      }
    };
    addMouseListener(mouse);
    addMouseMotionListener(mouse);
  }

  /** A small chart with no scrub cursor, for lists. */
  public static LineChart sparkline() {
    LineChart chart = new LineChart();
    chart.interactive = false;
    chart.setPreferredSize(new Dimension(72, 28));
    return chart;
  }

  /**
   * Replaces the data.
   *
   * @param data     the values, oldest first
   * @param baseline a reference value drawn as a dotted line, or NaN for none
   * @param lineColor the line's color
   */
  public void setData(List<Double> data, double baseline, Color lineColor) {
    this.values = data.stream().mapToDouble(Double::doubleValue).toArray();
    this.baseline = baseline;
    this.color = lineColor;
    this.hover = -1;
    repaint();
  }

  /** Text shown when there is no data. */
  public void setEmptyText(String text) {
    this.emptyText = text;
    repaint();
  }

  /** Called with the index under the mouse, or -1 when the mouse leaves. */
  public void setScrubListener(IntConsumer listener) {
    this.scrubListener = listener;
  }

  void setHover(int index) {
    if (index != hover) {
      hover = index;
      scrubListener.accept(index);
      repaint();
    }
  }

  int getHover() {
    return hover;
  }

  static int indexAt(int x, int width, int count) {
    if (count <= 1) {
      return count - 1;
    }
    double step = (width - 2.0 * PAD) / (count - 1);
    int index = (int) Math.round((x - PAD) / step);
    return Math.max(0, Math.min(count - 1, index));
  }

  /** Screen coordinates for each value; the range includes the baseline when there is one. */
  static double[][] layout(double[] data, double baseline, int width, int height) {
    double[] range = range(data, baseline);
    double[][] points = new double[data.length][2];
    for (int i = 0; i < data.length; i++) {
      points[i][0] = data.length == 1 ? width / 2.0
          : PAD + i * (width - 2.0 * PAD) / (data.length - 1);
      points[i][1] = y(data[i], range, height);
    }
    return points;
  }

  private static double[] range(double[] data, double baseline) {
    double min = Double.isNaN(baseline) ? Double.POSITIVE_INFINITY : baseline;
    double max = Double.isNaN(baseline) ? Double.NEGATIVE_INFINITY : baseline;
    for (double v : data) {
      min = Math.min(min, v);
      max = Math.max(max, v);
    }
    return new double[] {min, max};
  }

  private static double y(double value, double[] range, int height) {
    double span = range[1] - range[0];
    return span == 0 ? height / 2.0 : PAD + (range[1] - value) / span * (height - 2.0 * PAD);
  }

  @Override
  protected void paintComponent(Graphics graphics) {
    Graphics2D g = (Graphics2D) graphics.create();
    try {
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      g.setColor(getBackground() != null ? getBackground() : Theme.BACKGROUND);
      if (isOpaque()) {
        g.fillRect(0, 0, getWidth(), getHeight());
      }
      if (values.length == 0) {
        g.setColor(Theme.MUTED);
        int textWidth = g.getFontMetrics().stringWidth(emptyText);
        g.drawString(emptyText, (getWidth() - textWidth) / 2, getHeight() / 2);
        return;
      }
      if (!Double.isNaN(baseline)) {
        int y = (int) Math.round(y(baseline, range(values, baseline), getHeight()));
        g.setColor(Theme.MUTED);
        g.setStroke(new BasicStroke(1f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 1f,
            new float[] {2f, 4f}, 0f));
        g.drawLine(0, y, getWidth(), y);
      }
      double[][] points = layout(values, baseline, getWidth(), getHeight());
      Path2D line = new Path2D.Double();
      line.moveTo(points[0][0], points[0][1]);
      for (int i = 1; i < points.length; i++) {
        line.lineTo(points[i][0], points[i][1]);
      }
      g.setColor(color);
      g.setStroke(new BasicStroke(interactive ? 2.2f : 1.5f, BasicStroke.CAP_ROUND,
          BasicStroke.JOIN_ROUND));
      g.draw(line);
      if (hover >= 0 && hover < points.length) {
        int x = (int) Math.round(points[hover][0]);
        g.setColor(Theme.BORDER);
        g.setStroke(new BasicStroke(1f));
        g.drawLine(x, 0, x, getHeight());
        g.setColor(color);
        g.fillOval(x - 5, (int) Math.round(points[hover][1]) - 5, 10, 10);
      }
    } finally {
      g.dispose();
    }
  }
}
