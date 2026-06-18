package com.example.tubewidget;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

final class StaticStationRepository {
    private static StaticStationRepository instance;
    private final List<StationRecord> stations;

    private StaticStationRepository(List<StationRecord> stations) {
        this.stations = stations;
    }

    static synchronized StaticStationRepository get(Context context) throws Exception {
        if (instance == null) {
            instance = new StaticStationRepository(load(context));
        }
        return instance;
    }

    List<StationSuggestion> searchStations(String query) {
        String normalized = normalize(query);
        if (normalized.length() < 2) {
            return Collections.emptyList();
        }

        List<StationSuggestion> matches = new ArrayList<>();
        for (StationRecord station : stations) {
            if (station.searchName.contains(normalized)) {
                matches.add(new StationSuggestion(station.id, station.name, station.stationCode));
            }
            if (matches.size() >= 12) {
                break;
            }
        }
        return matches;
    }

    List<RouteOption> routeOptionsForStation(String stationId) {
        for (StationRecord station : stations) {
            if (station.id.equals(stationId) || station.hasRouteStopPoint(stationId)) {
                return station.routes;
            }
        }
        return Collections.emptyList();
    }

    String resolveStationId(String stationName) {
        String normalized = normalize(stationName);
        for (StationRecord station : stations) {
            if (station.searchName.equals(normalized)) {
                return station.id;
            }
        }
        for (StationRecord station : stations) {
            if (station.searchName.contains(normalized)) {
                return station.id;
            }
        }
        return "";
    }

    String stationCodeFor(String stationId, String stationName) {
        for (StationRecord station : stations) {
            if (station.id.equals(stationId) || station.hasRouteStopPoint(stationId)) {
                return station.stationCode;
            }
        }

        String normalized = normalize(stationName);
        for (StationRecord station : stations) {
            if (station.searchName.equals(normalized)) {
                return station.stationCode;
            }
        }
        for (StationRecord station : stations) {
            if (station.searchName.contains(normalized)) {
                return station.stationCode;
            }
        }
        return "";
    }

    private static List<StationRecord> load(Context context) throws Exception {
        StringBuilder json = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                context.getAssets().open("tfl_station_index.json"),
                StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                json.append(line);
            }
        }

        JSONObject index = new JSONObject(json.toString());
        JSONArray stationItems = index.getJSONArray("stations");
        JSONArray destinationFilters = index.optJSONArray("destinationFilters");
        List<StationRecord> records = new ArrayList<>();
        for (int i = 0; i < stationItems.length(); i++) {
            JSONObject station = stationItems.getJSONObject(i);
            JSONArray routeItems = station.getJSONArray("routes");
            List<RouteOption> routes = new ArrayList<>();
            for (int j = 0; j < routeItems.length(); j++) {
                JSONObject route = routeItems.getJSONObject(j);
                routes.add(new RouteOption(
                        route.getString("label"),
                        route.optString("widgetLabel", ""),
                        route.optString("optionType", ""),
                        route.optString("stopPointId", station.getString("id")),
                        route.getString("lineId"),
                        route.optString("mode", ""),
                        route.getString("direction"),
                        joinTokens(route.optJSONArray("matchTokens")),
                        joinTokens(route.optJSONArray("platformDirections")),
                        destinationFilter(route, destinationFilters)));
            }
            records.add(new StationRecord(
                    station.getString("id"),
                    station.getString("name"),
                    station.getString("searchName"),
                    station.optString("stationCode", ""),
                    routes));
        }
        return records;
    }

    private static String joinTokens(JSONArray tokens) {
        if (tokens == null) {
            return "";
        }
        List<String> values = new ArrayList<>();
        for (int i = 0; i < tokens.length(); i++) {
            String token = tokens.optString(i, "").trim();
            if (!token.isEmpty()) {
                values.add(token);
            }
        }
        return String.join("|", values);
    }

    private static String destinationFilter(JSONObject route, JSONArray destinationFilters) {
        JSONArray inlineFilter = route.optJSONArray("destinationFilter");
        if (inlineFilter != null) {
            return joinTokens(inlineFilter);
        }
        if (destinationFilters == null || !route.has("destinationFilterRef")) {
            return "";
        }
        int index = route.optInt("destinationFilterRef", -1);
        if (index < 0 || index >= destinationFilters.length()) {
            return "";
        }
        return joinTokens(destinationFilters.optJSONArray(index));
    }

    private static String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase().replaceAll("\\s+", " ");
    }

    private static final class StationRecord {
        final String id;
        final String name;
        final String searchName;
        final String stationCode;
        final List<RouteOption> routes;

        StationRecord(String id, String name, String searchName, String stationCode, List<RouteOption> routes) {
            this.id = id;
            this.name = name;
            this.searchName = searchName;
            this.stationCode = stationCode;
            this.routes = routes;
        }

        boolean hasRouteStopPoint(String stopPointId) {
            for (RouteOption route : routes) {
                if (route.stopPointId.equals(stopPointId)) {
                    return true;
                }
            }
            return false;
        }
    }
}
