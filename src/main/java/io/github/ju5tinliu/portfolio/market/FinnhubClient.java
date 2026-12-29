package io.github.ju5tinliu.portfolio.market;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.StringJoiner;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Sends requests to the Finnhub REST API (https://finnhub.io) and counts every request it
 * sends, so the app can report how many API calls it actually made.
 */
public class FinnhubClient {

  /** Environment variable holding the Finnhub API key. */
  public static final String API_KEY_ENV = "FINNHUB_API_KEY";

  /** Environment variable for the plan's calls-per-minute limit. */
  public static final String CALLS_PER_MINUTE_ENV = "FINNHUB_CALLS_PER_MINUTE";

  /** The free plan's limit, from Finnhub's x-ratelimit-limit response header. */
  public static final int FREE_PLAN_CALLS_PER_MINUTE = 60;

  static final String BASE_URL = "https://finnhub.io/api/v1";

  /** Sends one HTTP GET. */
  @FunctionalInterface
  public interface Transport {
    /**
     * Sends a GET request.
     *
     * @param uri the full request URI (it contains the API key, so never show it)
     * @return the response
     * @throws IOException if the request fails
     */
    Response get(URI uri) throws IOException;
  }

  /**
   * An HTTP response.
   *
   * @param status the HTTP status code
   * @param body   the response body
   */
  public record Response(int status, String body) {
  }

  private final String apiKey;
  private final Transport transport;
  private final RateLimiter limiter;
  private final AtomicLong requestCount = new AtomicLong();

  /**
   * Creates a client that reads the key from {@value #API_KEY_ENV} and the limit from
   * {@value #CALLS_PER_MINUTE_ENV}, and uses real HTTP.
   */
  public FinnhubClient() {
    this(System.getenv(API_KEY_ENV), httpTransport(),
            RateLimiter.perMinute(callsPerMinute(System.getenv(CALLS_PER_MINUTE_ENV))));
  }

  /**
   * Creates a client with no rate limit.
   *
   * @param apiKey    the Finnhub API key, or null/blank if there is none
   * @param transport sends the HTTP requests
   */
  public FinnhubClient(String apiKey, Transport transport) {
    this(apiKey, transport, RateLimiter.unlimited());
  }

  /**
   * Creates a client.
   *
   * @param apiKey    the Finnhub API key, or null/blank if there is none
   * @param transport sends the HTTP requests
   * @param limiter   keeps requests within the plan's rate limit
   */
  public FinnhubClient(String apiKey, Transport transport, RateLimiter limiter) {
    this.apiKey = apiKey == null ? "" : apiKey.trim();
    this.transport = transport;
    this.limiter = limiter;
  }

  static int callsPerMinute(String value) {
    try {
      return value == null ? FREE_PLAN_CALLS_PER_MINUTE : Integer.parseInt(value.trim());
    } catch (NumberFormatException e) {
      return FREE_PLAN_CALLS_PER_MINUTE;
    }
  }

  /**
   * Returns the rate limiter, for its counts.
   *
   * @return the limiter
   */
  public RateLimiter getLimiter() {
    return limiter;
  }

  /**
   * Returns whether an API key is configured.
   *
   * @return true if a key is set
   */
  public boolean hasApiKey() {
    return !apiKey.isEmpty();
  }

  /**
   * Returns how many requests this client has sent to Finnhub.
   *
   * @return the request count
   */
  public long getRequestCount() {
    return requestCount.get();
  }

  /**
   * Calls a Finnhub endpoint and parses the JSON response.
   *
   * @param path   the endpoint path, e.g. /quote
   * @param params query parameters, not including the key
   * @return the parsed JSON
   * @throws IOException if there is no key, the request fails, or the response is an error
   */
  public Object getJson(String path, Map<String, String> params) throws IOException {
    if (!hasApiKey()) {
      throw new IOException(API_KEY_ENV + " is not set, so live market data is unavailable. "
              + "Get a free key at https://finnhub.io/register");
    }
    StringJoiner query = new StringJoiner("&");
    params.forEach((k, v) -> query.add(encode(k) + "=" + encode(v)));
    query.add("token=" + encode(apiKey));
    URI uri = URI.create(BASE_URL + path + "?" + query);

    try {
      limiter.acquire();
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IOException("Interrupted while waiting for Finnhub's rate limit", e);
    }
    requestCount.incrementAndGet();
    Response response = transport.get(uri);
    switch (response.status()) {
      case 200:
        break;
      case 401:
        throw new IOException("Finnhub rejected the API key (check " + API_KEY_ENV + ").");
      case 403:
        throw new IOException("Your Finnhub plan doesn't include " + path + ".");
      case 429:
        throw new IOException("Finnhub's rate limit was reached. Try again in a minute.");
      default:
        throw new IOException("Finnhub request to " + path + " failed with HTTP "
                + response.status() + ".");
    }
    try {
      return Json.parse(response.body());
    } catch (IllegalArgumentException e) {
      throw new IOException("Finnhub sent a response that isn't valid JSON: " + e.getMessage());
    }
  }

  private static String encode(String value) {
    return URLEncoder.encode(value, StandardCharsets.UTF_8);
  }

  private static Transport httpTransport() {
    // The symbol list redirects to Finnhub's file server. NORMAL never follows HTTPS to HTTP.
    HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NORMAL).build();
    return uri -> {
      HttpRequest request = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(30))
              .header("Accept", "application/json").GET().build();
      try {
        HttpResponse<String> response = http.send(request,
                HttpResponse.BodyHandlers.ofString());
        return new Response(response.statusCode(), response.body());
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        throw new IOException("Request interrupted", e);
      }
    };
  }
}
