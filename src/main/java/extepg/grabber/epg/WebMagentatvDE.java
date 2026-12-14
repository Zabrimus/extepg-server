package extepg.grabber.epg;

import extepg.common.ShutdownState;
import extepg.json.Mapper;
import io.quarkus.logging.Log;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.util.function.Predicate;

public class WebMagentatvDE {
    private final HttpClient client;

    private String cookies = null;
    private String x_csrftoken = null;

    public WebMagentatvDE(HttpClient client) {
        this.client = client;
    }

    private static HttpRequest.Builder post(String url, String form) {
        return HttpRequest.newBuilder(URI.create(url))
                .header("Content-Type", HttpClients.FORM_CONTENT_TYPE)
                .POST(HttpRequest.BodyPublishers.ofString(form));
    }

    private void authenticate() throws IOException {
        if (x_csrftoken != null) {
            return;
        }

        HttpRequest request = post("https://api.prod.sngtv.magentatv.de/EPG/JSON/Authenticate",
                WebMagentatvDERequests.getAuthenticate()).build();

        HttpResponse<Void> response = HttpClients.send(client, request, HttpResponse.BodyHandlers.discarding());
        if (!HttpClients.isSuccessful(response)) {
            Log.errorf("Authentication failed (internalGrabber1): HTTP %s", response.statusCode());
            return;
        }

        StringBuilder newCookies = new StringBuilder();
        String token = null;
        for (String header : response.headers().allValues("Set-Cookie")) {
            // "NAME=wert; Path=/; ..." - Attribute sind optional
            String pair = header.split(";", 2)[0].trim();

            if (pair.startsWith("JSESSIONID=") || pair.startsWith("CSESSIONID=") || pair.startsWith("CSRFSESSION=")) {
                newCookies.append(pair).append("; ");
            }

            if (pair.startsWith("CSRFSESSION=")) {
                token = pair.substring("CSRFSESSION=".length());
            }
        }

        cookies = newCookies.toString().trim();
        x_csrftoken = token;
    }

    private void resetSession() {
        cookies = null;
        x_csrftoken = null;
    }

    private String postWithSession(String what, String url, String form, Predicate<String> isValid) throws IOException {
        String result = null;

        for (int attempt = 1; attempt <= 2; attempt++) {
            authenticate();

            if (x_csrftoken == null) {
                Log.error("Unable to authenticate internalGrabber1");
                return null;
            }

            HttpRequest request = post(url, form)
                    .header("Cookie", cookies)
                    .header("X_csrftoken", x_csrftoken)
                    .build();

            HttpResponse<String> response = HttpClients.sendString(client, request);
            if (!HttpClients.isSuccessful(response)) {
                resetSession();
                if (attempt == 2) {
                    Log.errorf("Unable to get %s: HTTP %s", what, response.statusCode());
                    return null;
                }
                continue;
            }

            result = response.body();
            if (isValid.test(result)) {
                return result;
            }

            if ("0".equals(Mapper.readText(result, "retcode"))) {
                return result;
            }

            resetSession();
        }

        return result;
    }

    public String getChannels() {
        try {
            return postWithSession("channels", "https://api.prod.sngtv.magentatv.de/EPG/JSON/AllChannel",
                    WebMagentatvDERequests.getChannels(), body -> Mapper.hasNonEmptyArray(body, "channellist"));
        } catch (IOException e) {
            ShutdownState.logError("Unable to get channels: " + e.getMessage());
            resetSession();
        }

        return null;
    }

    public String getEpg(LocalDate date, String siteId) {
        try {
            return postWithSession("EPG for site_id " + siteId, "https://api.prod.sngtv.magentatv.de/EPG/JSON/PlayBillList",
                    WebMagentatvDERequests.getEpg(date, siteId), body -> Mapper.hasNonEmptyArray(body, "playbilllist"));
        } catch (IOException e) {
            ShutdownState.logError("Unable to get EPG for site_id " + siteId + ": " + e.getMessage());
            resetSession();
        }

        return null;
    }
}