package com.example.tubewidget;

import org.junit.Assume;
import org.junit.Test;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;

public class TflLiveIntegrationTest {
    @Test
    public void fetchesLiveBrixtonVictoriaInboundWhenEnabled() throws Exception {
        Assume.assumeTrue("Set RUN_TFL_INTEGRATION=true to run live TfL tests.",
                "true".equalsIgnoreCase(System.getenv("RUN_TFL_INTEGRATION")));

        String apiKey = System.getenv("TFL_API_KEY");
        TflClient.ArrivalResult result = TflClient.fetchNextArrival(
                "victoria",
                "940GZZLUBXN",
                "outbound",
                apiKey,
                "walthamstow central",
                "northbound",
                "Brixton");

        assertNotNull(result.etaText);
        assertFalse(result.etaText.trim().isEmpty());
        assertFalse(TflClient.NO_ARRIVAL_TEXT.equals(result.etaText));
    }

    @Test
    public void fetchesLiveTotteridgeNorthernViaBankWhenAvailable() throws Exception {
        Assume.assumeTrue("Set RUN_TFL_INTEGRATION=true to run live TfL tests.",
                "true".equalsIgnoreCase(System.getenv("RUN_TFL_INTEGRATION")));

        String apiKey = System.getenv("TFL_API_KEY");
        String destinationFilter = "woodside park|west finchley|finchley central|east finchley|highgate|archway|tufnell park|kentish town|camden town|euston|king's cross st. pancras|angel|old street|moorgate|bank|london bridge|borough|elephant & castle|kennington|oval|stockwell|clapham north|clapham common|clapham south|balham|tooting bec|tooting broadway|colliers wood|south wimbledon|morden";
        String rawArrivals = get("https://api.tfl.gov.uk/StopPoint/940GZZLUTAW/Arrivals");
        Assume.assumeFalse(
                "TfL has no downstream Totteridge Northern via Bank arrivals right now.",
                TflClient.NO_ARRIVAL_TEXT.equals(TflClient.parseNextArrival(
                        rawArrivals,
                        "northern",
                        "bank",
                        "",
                        destinationFilter,
                        "Totteridge & Whetstone").etaText));

        TflClient.ArrivalResult result = TflClient.fetchNextArrival(
                "northern",
                "940GZZLUTAW",
                "inbound",
                apiKey,
                "bank",
                "",
                destinationFilter,
                "Totteridge & Whetstone");

        assertNotNull(result.etaText);
        assertFalse(result.etaText.trim().isEmpty());
        assertFalse(TflClient.NO_ARRIVAL_TEXT.equals(result.etaText));
    }

    private static String get(String address) throws Exception {
        HttpURLConnection connection = (HttpURLConnection) new URL(address).openConnection();
        connection.setConnectTimeout(8000);
        connection.setReadTimeout(8000);
        connection.setRequestMethod("GET");

        int statusCode = connection.getResponseCode();
        InputStream stream = statusCode >= 200 && statusCode < 300
                ? connection.getInputStream()
                : connection.getErrorStream();

        try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            StringBuilder response = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                response.append(line);
            }
            if (statusCode < 200 || statusCode >= 300) {
                throw new IllegalStateException("TfL returned HTTP " + statusCode + ": " + response);
            }
            return response.toString();
        } finally {
            connection.disconnect();
        }
    }
}
