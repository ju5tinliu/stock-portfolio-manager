package io.github.ju5tinliu.portfolio.trading;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerException;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import org.xml.sax.SAXException;

/**
 * Saves the paper account and its orders to an XML file, and loads them back.
 */
public class TradingStore implements OrderEngine.Saver {

  /**
   * What was loaded.
   *
   * @param account the account
   * @param orders  its orders, oldest first
   */
  public record State(PaperAccount account, List<Order> orders) {
  }

  private final File file;

  /**
   * Creates a store for one file.
   *
   * @param file where the account is saved
   */
  public TradingStore(File file) {
    this.file = file;
  }

  /**
   * Loads the saved account, or returns a new account with
   * {@link PaperAccount#STARTING_CASH} if nothing has been saved.
   *
   * @return the account and orders
   * @throws IOException if the file exists but can't be read
   */
  public State load() throws IOException {
    if (!file.isFile()) {
      return new State(new PaperAccount(), new ArrayList<>());
    }
    try {
      DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
      factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
      Element root = factory.newDocumentBuilder().parse(file).getDocumentElement();
      List<Position> positions = new ArrayList<>();
      NodeList nodes = root.getElementsByTagName("Position");
      for (int i = 0; i < nodes.getLength(); i++) {
        Element e = (Element) nodes.item(i);
        positions.add(new Position(e.getAttribute("symbol"), number(e, "quantity"),
                number(e, "averageCost")));
      }
      List<Order> orders = new ArrayList<>();
      nodes = root.getElementsByTagName("Order");
      for (int i = 0; i < nodes.getLength(); i++) {
        Element e = (Element) nodes.item(i);
        String closed = e.getAttribute("closedAt");
        orders.add(new Order(Long.parseLong(e.getAttribute("id")), e.getAttribute("symbol"),
                Side.valueOf(e.getAttribute("side")), OrderType.valueOf(e.getAttribute("type")),
                number(e, "quantity"), number(e, "triggerPrice"),
                OrderStatus.valueOf(e.getAttribute("status")),
                Instant.parse(e.getAttribute("createdAt")),
                closed.isEmpty() ? null : Instant.parse(closed), number(e, "fillPrice"),
                e.getAttribute("note")));
      }
      return new State(new PaperAccount(number(root, "cash"), number(root, "realizedProfit"),
              positions), orders);
    } catch (ParserConfigurationException | SAXException | RuntimeException e) {
      throw new IOException("The paper account file " + file + " is damaged: "
              + e.getMessage(), e);
    }
  }

  private static double number(Element e, String name) {
    return Double.parseDouble(e.getAttribute(name));
  }

  @Override
  public void save(PaperAccount account, List<Order> orders) throws IOException {
    try {
      DocumentBuilder builder = DocumentBuilderFactory.newInstance().newDocumentBuilder();
      Document doc = builder.newDocument();
      Element root = doc.createElement("PaperAccount");
      root.setAttribute("cash", Double.toString(account.getCash()));
      root.setAttribute("realizedProfit", Double.toString(account.getRealizedProfit()));
      doc.appendChild(root);
      for (Position p : account.getPositions()) {
        Element e = doc.createElement("Position");
        e.setAttribute("symbol", p.symbol());
        e.setAttribute("quantity", Double.toString(p.quantity()));
        e.setAttribute("averageCost", Double.toString(p.averageCost()));
        root.appendChild(e);
      }
      for (Order o : orders) {
        Element e = doc.createElement("Order");
        e.setAttribute("id", Long.toString(o.id()));
        e.setAttribute("symbol", o.symbol());
        e.setAttribute("side", o.side().name());
        e.setAttribute("type", o.type().name());
        e.setAttribute("quantity", Double.toString(o.quantity()));
        e.setAttribute("triggerPrice", Double.toString(o.triggerPrice()));
        e.setAttribute("status", o.status().name());
        e.setAttribute("createdAt", o.createdAt().toString());
        e.setAttribute("closedAt", o.closedAt() == null ? "" : o.closedAt().toString());
        e.setAttribute("fillPrice", Double.toString(o.fillPrice()));
        e.setAttribute("note", o.note());
        root.appendChild(e);
      }
      Path target = file.toPath().toAbsolutePath();
      Files.createDirectories(target.getParent());
      Path temp = Files.createTempFile(target.getParent(), "account", ".tmp");
      try {
        Transformer transformer = TransformerFactory.newInstance().newTransformer();
        transformer.setOutputProperty(OutputKeys.INDENT, "yes");
        transformer.transform(new DOMSource(doc), new StreamResult(temp.toFile()));
        Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE);
      } finally {
        Files.deleteIfExists(temp);
      }
    } catch (ParserConfigurationException | TransformerException e) {
      throw new IOException("Couldn't save the paper account: " + e.getMessage(), e);
    }
  }
}
