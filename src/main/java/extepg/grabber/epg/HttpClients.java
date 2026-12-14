package extepg.grabber.epg;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.io.UncheckedIOException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;

public final class HttpClients {

    static final Duration CALL_TIMEOUT = Duration.ofMinutes(5);
    static final String FORM_CONTENT_TYPE = "application/x-www-form-urlencoded; charset=utf-8";

    private static final Pattern CHARSET = Pattern.compile("charset=\"?([^;\"]+)", Pattern.CASE_INSENSITIVE);

    private HttpClients() {
    }

    public static HttpClient create() {
        return HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(30))
                // wie zuvor bei OkHttp: Weiterleitungen folgen (aber nicht von https nach http)
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
    }

    static <T> HttpResponse<T> send(HttpClient client, HttpRequest request, HttpResponse.BodyHandler<T> handler) throws IOException {
        return send(client, request, handler, CALL_TIMEOUT);
    }

    public static <T> HttpResponse<T> send(HttpClient client, HttpRequest request, HttpResponse.BodyHandler<T> handler,
                                           Duration callTimeout) throws IOException {

        CompletableFuture<HttpResponse<T>> future = client.sendAsync(request, handler);
        try {
            return future.get(callTimeout.toMillis(), TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            future.cancel(true);

            throw new HttpTimeoutException("Request to " + request.uri() + " did not complete within " + callTimeout);
        } catch (InterruptedException e) {
            future.cancel(true);
            Thread.currentThread().interrupt();

            throw new InterruptedIOException("Request to " + request.uri() + " interrupted");
        } catch (ExecutionException e) {
            if (e.getCause() instanceof IOException io) {
                throw io;
            }

            if (e.getCause() instanceof UncheckedIOException io) {
                throw io.getCause();
            }

            throw new IOException("Request to " + request.uri() + " failed", e.getCause());
        }
    }

    static HttpResponse<byte[]> sendBytes(HttpClient client, HttpRequest request) throws IOException {
        return send(client, acceptGzip(request), info -> HttpResponse.BodySubscribers.mapping(
                HttpResponse.BodySubscribers.ofByteArray(), bytes -> decode(bytes, info)));
    }

    static HttpResponse<String> sendString(HttpClient client, HttpRequest request) throws IOException {
        return send(client, acceptGzip(request), info -> HttpResponse.BodySubscribers.mapping(
                HttpResponse.BodySubscribers.ofByteArray(), bytes -> new String(decode(bytes, info), charsetOf(info))));
    }

    private static HttpRequest acceptGzip(HttpRequest request) {
        return HttpRequest.newBuilder(request, (name, value) -> true)
                .setHeader("Accept-Encoding", "gzip")
                .build();
    }

    private static byte[] decode(byte[] body, HttpResponse.ResponseInfo info) {
        String encoding = info.headers().firstValue("Content-Encoding").orElse("").trim();
        if (!encoding.equalsIgnoreCase("gzip") && !encoding.equalsIgnoreCase("x-gzip")) {
            return body;
        }

        try (GZIPInputStream in = new GZIPInputStream(new ByteArrayInputStream(body))) {
            return in.readAllBytes();
        } catch (IOException e) {
            throw new UncheckedIOException("Invalid gzip response", e);
        }
    }

    private static Charset charsetOf(HttpResponse.ResponseInfo info) {
        Matcher m = CHARSET.matcher(info.headers().firstValue("Content-Type").orElse(""));
        if (m.find()) {
            try {
                return Charset.forName(m.group(1).trim());
            } catch (IllegalArgumentException e) {
                // unbekannter Zeichensatz: wie BodyHandlers.ofString() auf UTF-8 zurückfallen
            }
        }

        return StandardCharsets.UTF_8;
    }

    static boolean isSuccessful(HttpResponse<?> response) {
        return response.statusCode() >= 200 && response.statusCode() < 300;
    }
}
