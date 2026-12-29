package io.github.ju5tinliu.portfolio.market;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public class JsonTest {

  @Test
  public void parsesQuoteObject() {
    Map<?, ?> m = (Map<?, ?>) Json.parse(
            " {\"c\": 261.74, \"d\": -0.5, \"dp\": null, \"t\": 1582641000, \"ok\": true} ");
    assertEquals(261.74, (Double) m.get("c"), 0);
    assertEquals(-0.5, (Double) m.get("d"), 0);
    assertNull(m.get("dp"));
    assertTrue(m.containsKey("dp"));
    assertEquals(1582641000.0, (Double) m.get("t"), 0);
    assertEquals(Boolean.TRUE, m.get("ok"));
  }

  @Test
  public void parsesNestedArraysAndEmptyValues() {
    List<?> list = (List<?>) Json.parse("[{}, [], [1, 2.5e2, -3E-1], false, \"x\"]");
    assertEquals(Collections.emptyMap(), list.get(0));
    assertEquals(Collections.emptyList(), list.get(1));
    assertEquals(Arrays.asList(1.0, 250.0, -0.3), list.get(2));
    assertEquals(Boolean.FALSE, list.get(3));
    assertEquals("x", list.get(4));
  }

  @Test
  public void decodesStringEscapes() {
    assertEquals("a\"b\\c/d\b\f\n\r\tÉ",
            Json.parse("\"a\\\"b\\\\c\\/d\\b\\f\\n\\r\\t\\u00c9\""));
  }

  @Test
  public void rejectsInvalidJson() {
    String[] bad = {null, "", "{", "[1,", "[1 2]", "{\"a\" 1}", "{\"a\":1 \"b\":2}", "{1:2}",
                    "tru", "nul", "-", "\"abc", "\"\\x\"", "\"\\u12\"", "\"\\uZZZZ\"",
                    "@", "{} extra", "<html>"};
    for (String text : bad) {
      try {
        Json.parse(text);
        fail("accepted: " + text);
      } catch (IllegalArgumentException expected) {
        // ok
      }
    }
  }
}
