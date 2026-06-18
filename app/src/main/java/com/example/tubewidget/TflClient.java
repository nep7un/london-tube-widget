package com.example.tubewidget;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URLEncoder;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;

final class TflClient {
    static final String NO_ARRIVAL_TEXT = "...";

    private TflClient() {
    }

    static String fetchNextArrivalText(String lineId, String stopPointId, String direction, String apiKey) throws Exception {
        return fetchNextArrivalText(lineId, stopPointId, direction, apiKey, "");
    }

    static String fetchNextArrivalText(String lineId, String stopPointId, String direction, String apiKey, String branchFilter) throws Exception {
        return fetchNextArrivalText(lineId, stopPointId, direction, apiKey, branchFilter, "");
    }

    static String fetchNextArrivalText(String lineId, String stopPointId, String direction, String apiKey, String branchFilter, String platformFilter) throws Exception {
        return fetchNextArrival(lineId, stopPointId, direction, apiKey, branchFilter, platformFilter, "", "").etaText;
    }

    static ArrivalResult fetchNextArrival(
            String lineId,
            String stopPointId,
            String direction,
            String apiKey,
            String branchFilter,
            String platformFilter,
            String stationName) throws Exception {
        return fetchNextArrival(lineId, stopPointId, direction, apiKey, branchFilter, platformFilter, "", stationName);
    }

    static ArrivalResult fetchNextArrival(
            String lineId,
            String stopPointId,
            String direction,
            String apiKey,
            String branchFilter,
            String platformFilter,
            String destinationFilter,
            String stationName) throws Exception {
        return fetchNextArrival(
                lineId,
                stopPointId,
                direction,
                apiKey,
                branchFilter,
                platformFilter,
                destinationFilter,
                stationName,
                "",
                "");
    }

    static ArrivalResult fetchNextArrival(
            String lineId,
            String stopPointId,
            String direction,
            String apiKey,
            String branchFilter,
            String platformFilter,
            String destinationFilter,
            String stationName,
            String timetableToStopPointId,
            String timetableViaStopPointId) throws Exception {
        String url = "https://api.tfl.gov.uk/StopPoint/"
                + encode(stopPointId)
                + "/Arrivals";

        if (apiKey != null && !apiKey.isEmpty()) {
            url += "?app_key=" + encode(apiKey);
        }

        ArrivalResult result = parseNextArrival(get(url), lineId, branchFilter, platformFilter, destinationFilter, stationName);
        if (!NO_ARRIVAL_TEXT.equals(result.etaText) || isBlank(timetableToStopPointId)) {
            return result;
        }

        ArrivalResult scheduledResult = fetchScheduledArrival(lineId, stopPointId, timetableToStopPointId, apiKey, timetableViaStopPointId);
        return NO_ARRIVAL_TEXT.equals(scheduledResult.etaText) ? result : scheduledResult;
    }

    static String resolveStopPointId(String station, String apiKey) throws Exception {
        if (station == null || station.trim().isEmpty()) {
            return "940GZZLUBXN";
        }

        String trimmed = station.trim();
        if (trimmed.startsWith("940")) {
            return trimmed;
        }

        String url = "https://api.tfl.gov.uk/StopPoint/Search/"
                + encodePath(trimmed)
                + "?modes=tube";

        if (apiKey != null && !apiKey.isEmpty()) {
            url += "&app_key=" + encode(apiKey);
        }

        return parseFirstStopPointId(get(url), station);
    }

    static List<StationSuggestion> searchStations(String query, String apiKey) throws Exception {
        String url = "https://api.tfl.gov.uk/StopPoint/Search/"
                + encodePath(query)
                + "?modes=tube";

        if (apiKey != null && !apiKey.isEmpty()) {
            url += "&app_key=" + encode(apiKey);
        }

        return parseStationSuggestions(get(url));
    }

    static List<RouteOption> fetchRouteOptionsForStation(String stopPointId, String apiKey) throws Exception {
        String arrivalsUrl = "https://api.tfl.gov.uk/StopPoint/"
                + encode(stopPointId)
                + "/Arrivals";
        String stopPointUrl = "https://api.tfl.gov.uk/StopPoint/"
                + encode(stopPointId);

        if (apiKey != null && !apiKey.isEmpty()) {
            arrivalsUrl += "?app_key=" + encode(apiKey);
            stopPointUrl += "?app_key=" + encode(apiKey);
        }

        return parseRouteOptions(get(arrivalsUrl), stopPointId, get(stopPointUrl));
    }

    static String parseNextArrivalText(String json) throws Exception {
        return parseNextArrivalText(json, "");
    }

    static String parseNextArrivalText(String json, String branchFilter) throws Exception {
        return parseNextArrivalText(json, "", branchFilter);
    }

    static String parseNextArrivalText(String json, String lineId, String branchFilter) throws Exception {
        return parseNextArrivalText(json, lineId, branchFilter, "");
    }

    static String parseNextArrivalText(String json, String lineId, String branchFilter, String platformFilter) throws Exception {
        return parseNextArrival(json, lineId, branchFilter, platformFilter, "", "").etaText;
    }

    static ArrivalResult parseNextArrival(String json, String lineId, String branchFilter, String platformFilter, String stationName) throws Exception {
        return parseNextArrival(json, lineId, branchFilter, platformFilter, "", stationName);
    }

    static ArrivalResult parseNextArrival(String json, String lineId, String branchFilter, String platformFilter, String destinationFilter, String stationName) throws Exception {
        JSONArray arrivals = new JSONArray(json);
        List<ArrivalCandidate> candidates = new ArrayList<>();

        for (int i = 0; i < arrivals.length(); i++) {
            JSONObject arrival = arrivals.getJSONObject(i);
            if (!matchesLine(arrival, lineId)) {
                continue;
            }
            MatchResult match = matchesRoute(arrival, lineId, branchFilter, platformFilter, destinationFilter);
            if (!match.matches) {
                continue;
            }
            int timeToStation = arrival.optInt("timeToStation", -1);
            if (timeToStation >= 0) {
                candidates.add(new ArrivalCandidate(
                        timeToStation,
                        destinationLabel(arrival),
                        liveAdvertisedLabel(arrival),
                        match.platformFallback,
                        samePlace(destinationLabel(arrival), stationName)));
            }
        }

        if (candidates.isEmpty()) {
            return new ArrivalResult(NO_ARRIVAL_TEXT, "", "", false, false);
        }

        candidates.sort(Comparator.comparingInt(candidate -> candidate.seconds));
        ArrivalCandidate candidate = candidates.get(0);
        return new ArrivalResult(
                candidate.seconds,
                formatEtaText(candidate.seconds, WidgetSettings.ETA_FORMAT_ROUNDED),
                candidate.destinationLabel,
                candidate.liveAdvertisedLabel,
                candidate.platformFallback,
                candidate.destinationIsStation);
    }

    static String formatEtaText(int seconds, String etaFormat) {
        if (seconds < 0) {
            return NO_ARRIVAL_TEXT;
        }
        if (seconds < 60) {
            return seconds + (seconds == 1 ? " sec" : " secs");
        }
        if (WidgetSettings.ETA_FORMAT_CLOCK.equals(etaFormat)) {
            int minutes = seconds / 60;
            int remainderSeconds = seconds % 60;
            return minutes + ":" + (remainderSeconds < 10 ? "0" : "") + remainderSeconds;
        }

        int minutes = Math.max(1, Math.round(seconds / 60f));
        return minutes + (minutes == 1 ? " min" : " mins");
    }

    static ArrivalResult parseScheduledArrival(String json, String viaStopPointId, Calendar now) throws Exception {
        JSONObject response = new JSONObject(json);
        JSONObject timetable = response.optJSONObject("timetable");
        if (timetable == null) {
            return new ArrivalResult(NO_ARRIVAL_TEXT, "", "", false, false);
        }

        JSONArray routes = timetable.optJSONArray("routes");
        if (routes == null || routes.length() == 0) {
            return new ArrivalResult(NO_ARRIVAL_TEXT, "", "", false, false);
        }

        Set<String> viaIntervalIds = timetableIntervalIdsForViaStop(routes, viaStopPointId);
        int nowSeconds = secondsFromMidnight(now);
        int dayOfWeek = now.get(Calendar.DAY_OF_WEEK);
        int bestSeconds = -1;

        for (int i = 0; i < routes.length(); i++) {
            JSONObject route = routes.getJSONObject(i);
            JSONArray schedules = route.optJSONArray("schedules");
            if (schedules == null) {
                continue;
            }

            for (int j = 0; j < schedules.length(); j++) {
                JSONObject schedule = schedules.getJSONObject(j);
                if (!scheduleAppliesToday(schedule.optString("name", ""), dayOfWeek)) {
                    continue;
                }
                JSONArray journeys = schedule.optJSONArray("knownJourneys");
                if (journeys == null) {
                    continue;
                }

                for (int k = 0; k < journeys.length(); k++) {
                    JSONObject journey = journeys.getJSONObject(k);
                    String intervalId = String.valueOf(journey.opt("intervalId"));
                    if (!viaIntervalIds.isEmpty() && !viaIntervalIds.contains(intervalId)) {
                        continue;
                    }

                    int journeySeconds = timetableJourneySeconds(journey);
                    while (journeySeconds < nowSeconds) {
                        journeySeconds += 24 * 60 * 60;
                    }
                    int secondsUntil = journeySeconds - nowSeconds;
                    if (bestSeconds < 0 || secondsUntil < bestSeconds) {
                        bestSeconds = secondsUntil;
                    }
                }
            }
        }

        if (bestSeconds < 0) {
            return new ArrivalResult(NO_ARRIVAL_TEXT, "", "", false, false);
        }
        return new ArrivalResult(
                bestSeconds,
                formatEtaText(bestSeconds, WidgetSettings.ETA_FORMAT_ROUNDED),
                "",
                "",
                false,
                false);
    }

    static List<RouteOption> parseRouteOptions(String json) throws Exception {
        return parseRouteOptions(json, "");
    }

    static List<RouteOption> parseRouteOptions(String json, String stopPointId) throws Exception {
        return parseRouteOptions(json, stopPointId, "");
    }

    static List<RouteOption> parseRouteOptions(String json, String stopPointId, String stopPointJson) throws Exception {
        JSONArray arrivals = new JSONArray(json);
        Map<String, RouteOption> routes = new LinkedHashMap<>();

        for (int i = 0; i < arrivals.length(); i++) {
            JSONObject arrival = arrivals.getJSONObject(i);
            String lineId = arrival.optString("lineId", "");
            String lineName = arrival.optString("lineName", "");
            String direction = arrival.optString("direction", WidgetSettings.DEFAULT_DIRECTION);
            if (lineId.isEmpty() || lineName.isEmpty()) {
                continue;
            }

            String platform = arrival.optString("platformName", "");
            String label = lineName;
            String platformFilter = "";
            String advertisedDirection = advertisedPlatformDirection(platform);
            if (!advertisedDirection.isEmpty()) {
                label = lineName + " " + advertisedDirection;
                platformFilter = advertisedDirection;
            }
            String key = lineId + "|" + direction + "|" + platformFilter;
            routes.putIfAbsent(key, new RouteOption(label, "", lineId, "", direction, "", platformFilter));
        }

        addStopPointLineOptions(stopPointJson, routes);

        List<RouteOption> options = new ArrayList<>(routes.values());
        options.sort(Comparator.comparing(option -> option.label));
        return options;
    }

    static String parseFirstStopPointId(String json, String station) throws Exception {
        JSONObject result = new JSONObject(json);
        JSONArray matches = result.optJSONArray("matches");
        if (matches == null || matches.length() == 0) {
            throw new IllegalStateException("No TfL station match for " + station);
        }
        return matches.getJSONObject(0).getString("id");
    }

    static List<StationSuggestion> parseStationSuggestions(String json) throws Exception {
        JSONObject result = new JSONObject(json);
        JSONArray matches = result.optJSONArray("matches");
        List<StationSuggestion> suggestions = new ArrayList<>();

        if (matches == null) {
            return suggestions;
        }

        for (int i = 0; i < matches.length(); i++) {
            JSONObject match = matches.getJSONObject(i);
            String id = match.optString("id", "");
            String name = match.optString("name", "");
            if (!id.isEmpty() && !name.isEmpty()) {
                suggestions.add(new StationSuggestion(id, name));
            }
        }

        return suggestions;
    }

    static List<RouteOption> parseStopPointLineOptions(String json) throws Exception {
        Map<String, RouteOption> routes = new LinkedHashMap<>();
        addStopPointLineOptions(json, routes);
        List<RouteOption> options = new ArrayList<>(routes.values());
        options.sort(Comparator.comparing(option -> option.label));
        return options;
    }

    private static String advertisedPlatformDirection(String platformName) {
        String normalized = normalizeArrivalMatchText(platformName);
        String[] directions = {
                "northbound",
                "southbound",
                "eastbound",
                "westbound",
                "clockwise",
                "anticlockwise",
                "anti clockwise"
        };
        for (String direction : directions) {
            if (containsToken(normalized, direction)) {
                return displayWords(direction);
            }
        }
        return "";
    }

    private static boolean matchesBranch(JSONObject arrival, String branchFilter) {
        if (branchFilter == null || branchFilter.trim().isEmpty()) {
            return true;
        }

        String text = arrivalText(arrival);
        for (String token : branchFilter.split("\\|")) {
            String needle = normalize(token);
            if (!needle.isEmpty() && branchTokenMatches(text, needle)) {
                return true;
            }
        }
        return false;
    }

    private static MatchResult matchesRoute(JSONObject arrival, String lineId, String branchFilter, String platformFilter, String destinationFilter) {
        if ((branchFilter == null || branchFilter.trim().isEmpty())
                && (destinationFilter == null || destinationFilter.trim().isEmpty())) {
            return new MatchResult(true, false);
        }

        if (isBlank(branchFilter) && !isBlank(platformFilter) && !matchesPlatform(arrival, platformFilter)) {
            return new MatchResult(false, false);
        }

        boolean branchMatches = matchesBranch(arrival, branchFilter);
        boolean destinationMatches = matchesDestination(arrival, destinationFilter);
        if (isBlank(branchFilter) && !destinationMatches) {
            return new MatchResult(false, false);
        }
        if (isBlank(branchFilter) && destinationMatches) {
            return new MatchResult(true, true);
        }

        if (branchMatches) {
            if (!isBlank(destinationFilter) && !destinationMatches) {
                return new MatchResult(false, false);
            }
            return new MatchResult(true, destinationMatches && !destinationMatchesBranchOnly(arrival, branchFilter));
        }

        if (destinationMatches && !requiresBranchMarker(branchFilter, destinationFilter)) {
            return new MatchResult(true, true);
        }

        if (!allowsPlatformFallback(lineId)) {
            return new MatchResult(false, false);
        }

        boolean platformMatches = matchesPlatform(arrival, platformFilter);
        return new MatchResult(platformMatches, platformMatches);
    }

    private static boolean matchesDestination(JSONObject arrival, String destinationFilter) {
        if (isBlank(destinationFilter)) {
            return false;
        }

        String text = destinationText(arrival);
        for (String token : destinationFilter.split("\\|")) {
            String needle = normalize(token);
            if (!needle.isEmpty() && branchTokenMatches(text, needle)) {
                return true;
            }
        }
        return false;
    }

    private static boolean destinationMatchesBranchOnly(JSONObject arrival, String branchFilter) {
        String destination = destinationText(arrival);
        for (String token : branchFilter.split("\\|")) {
            String needle = normalize(token);
            if (!needle.isEmpty() && branchTokenMatches(destination, needle)) {
                return true;
            }
        }
        return false;
    }

    private static boolean requiresBranchMarker(String branchFilter, String destinationFilter) {
        if (isBlank(branchFilter)) {
            return false;
        }
        if (isBlank(destinationFilter)) {
            return true;
        }
        String finalDestination = finalDestinationToken(destinationFilter);
        for (String branchToken : branchFilter.split("\\|")) {
            String normalized = normalizeArrivalMatchText(branchToken);
            if (!normalized.isEmpty() && normalized.equals(finalDestination)) {
                return false;
            }
        }
        return true;
    }

    private static String finalDestinationToken(String destinationFilter) {
        String finalToken = "";
        for (String token : destinationFilter.split("\\|")) {
            String normalized = normalizeArrivalMatchText(token);
            if (!normalized.isEmpty()) {
                finalToken = normalized;
            }
        }
        return finalToken;
    }

    private static boolean allowsPlatformFallback(String lineId) {
        String normalized = normalize(lineId);
        return "victoria".equals(normalized)
                || "bakerloo".equals(normalized)
                || "jubilee".equals(normalized)
                || "waterloo-city".equals(normalized);
    }

    private static boolean matchesPlatform(JSONObject arrival, String platformFilter) {
        if (isBlank(platformFilter)) {
            return false;
        }

        String platformName = arrival.optString("platformName", "");
        for (String token : platformFilter.split("\\|")) {
            String needle = normalize(token);
            if (!needle.isEmpty() && branchTokenMatches(platformName, needle)) {
                return true;
            }
        }
        return false;
    }

    private static boolean matchesLine(JSONObject arrival, String lineId) {
        if (isBlank(lineId)) {
            return true;
        }
        return normalize(lineId).equals(normalize(arrival.optString("lineId", "")));
    }

    private static boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }

    private static boolean branchTokenMatches(String text, String needle) {
        String normalizedText = normalizeArrivalMatchText(text);
        String normalizedNeedle = normalizeArrivalMatchText(needle);
        return !normalizedNeedle.isEmpty()
                && (" " + normalizedText + " ").contains(" " + normalizedNeedle + " ");
    }

    private static boolean containsToken(String text, String needle) {
        String normalizedText = normalizeArrivalMatchText(text);
        String normalizedNeedle = normalizeArrivalMatchText(needle);
        return !normalizedNeedle.isEmpty()
                && (" " + normalizedText + " ").contains(" " + normalizedNeedle + " ");
    }

    private static String normalizeArrivalMatchText(String value) {
        String text = normalize(value)
                .replace("charing x", "charing cross")
                .replaceAll("\\bcx\\b", "charing cross")
                .replace(" underground station", "")
                .replace(" dlr station", "")
                .replace(" rail station", "")
                .replace(" tram stop", "")
                .replaceAll("[^a-z0-9]+", " ")
                .trim();
        return text.replaceAll("\\s+", " ");
    }

    private static void addStopPointLineOptions(String json, Map<String, RouteOption> routes) throws Exception {
        if (json == null || json.trim().isEmpty()) {
            return;
        }

        JSONObject stopPoint = new JSONObject(json);
        JSONArray lines = stopPoint.optJSONArray("lines");
        if (lines == null) {
            return;
        }

        for (int i = 0; i < lines.length(); i++) {
            JSONObject line = lines.getJSONObject(i);
            String modeName = line.optString("modeName", "");
            if (!"tube".equals(modeName)) {
                continue;
            }

            String lineId = line.optString("id", "");
            String lineName = line.optString("name", "");
            if (lineId.isEmpty() || lineName.isEmpty()) {
                continue;
            }

            putRoute(routes, new RouteOption(lineName, lineId, WidgetSettings.DEFAULT_DIRECTION, ""));
        }
    }

    private static void putRoute(Map<String, RouteOption> routes, RouteOption option) {
        String key = option.lineId + "|" + option.direction + "|" + option.branchFilter + "|" + option.platformFilter;
        routes.putIfAbsent(key, option);
    }

    private static String arrivalText(JSONObject arrival) {
        return normalize(arrival.optString("platformName", "")
                + " "
                + arrival.optString("towards", "")
                + " "
                + arrival.optString("destinationName", ""));
    }

    private static String destinationText(JSONObject arrival) {
        return normalize(destinationOnly(arrival.optString("towards", ""))
                + " "
                + arrival.optString("destinationName", ""));
    }

    private static String destinationOnly(String value) {
        if (value == null) {
            return "";
        }
        return value.replaceAll("(?i)\\s+via\\s+.*$", "").trim();
    }

    private static String destinationLabel(JSONObject arrival) {
        String destination = cleanDestinationName(arrival.optString("destinationName", ""));
        if (!destination.isEmpty()) {
            return destination;
        }
        String towards = cleanDestinationName(arrival.optString("towards", ""));
        if (!towards.isEmpty()) {
            return towards;
        }
        return "";
    }

    private static String liveAdvertisedLabel(JSONObject arrival) {
        String lineName = arrival.optString("lineName", "");
        if (lineName.trim().isEmpty()) {
            lineName = lineNameFromId(arrival.optString("lineId", ""));
        }

        String advertised = cleanDestinationName(arrival.optString("towards", ""));
        if (advertised.isEmpty()) {
            advertised = destinationLabel(arrival);
        }
        if (advertised.isEmpty()) {
            return "";
        }
        return lineName + " " + advertised;
    }

    private static String lineNameFromId(String lineId) {
        String value = cleanDestinationName(lineId).trim();
        if (value.isEmpty()) {
            return "";
        }
        return displayWords(value.replace('-', ' '));
    }

    private static String displayWords(String value) {
        StringBuilder display = new StringBuilder();
        for (String part : normalizeArrivalMatchText(value).split("\\s+")) {
            if (part.isEmpty()) {
                continue;
            }
            if (display.length() > 0) {
                display.append(' ');
            }
            display.append(Character.toUpperCase(part.charAt(0)));
            if (part.length() > 1) {
                display.append(part.substring(1));
            }
        }
        return display.toString();
    }

    private static String cleanDestinationName(String value) {
        String cleaned = value == null ? "" : value.trim();
        String[] suffixes = {
                " Underground Station",
                " DLR Station",
                " Rail Station",
                " Tram Stop",
                " Station"
        };
        for (String suffix : suffixes) {
            if (cleaned.toLowerCase().endsWith(suffix.toLowerCase())) {
                return cleaned.substring(0, cleaned.length() - suffix.length()).trim();
            }
        }
        return cleaned;
    }

    private static boolean samePlace(String first, String second) {
        return !normalizeArrivalMatchText(first).isEmpty()
                && normalizeArrivalMatchText(first).equals(normalizeArrivalMatchText(second));
    }

    private static ArrivalResult fetchScheduledArrival(
            String lineId,
            String fromStopPointId,
            String toStopPointId,
            String apiKey,
            String viaStopPointId) throws Exception {
        String url = "https://api.tfl.gov.uk/Line/"
                + encode(lineId)
                + "/Timetable/"
                + encode(fromStopPointId)
                + "/to/"
                + encode(toStopPointId);
        if (!isBlank(apiKey)) {
            url += "?app_key=" + encode(apiKey);
        }
        return parseScheduledArrival(
                get(url),
                viaStopPointId,
                Calendar.getInstance(TimeZone.getTimeZone("Europe/London")));
    }

    private static Set<String> timetableIntervalIdsForViaStop(JSONArray routes, String viaStopPointId) throws Exception {
        Set<String> intervalIds = new HashSet<>();
        if (isBlank(viaStopPointId)) {
            return intervalIds;
        }

        for (int i = 0; i < routes.length(); i++) {
            JSONObject route = routes.getJSONObject(i);
            JSONArray stationIntervals = route.optJSONArray("stationIntervals");
            if (stationIntervals == null) {
                continue;
            }
            for (int j = 0; j < stationIntervals.length(); j++) {
                JSONObject stationInterval = stationIntervals.getJSONObject(j);
                JSONArray intervals = stationInterval.optJSONArray("intervals");
                if (intervals == null) {
                    continue;
                }
                for (int k = 0; k < intervals.length(); k++) {
                    JSONObject interval = intervals.getJSONObject(k);
                    if (viaStopPointId.equals(interval.optString("stopId", ""))) {
                        intervalIds.add(String.valueOf(stationInterval.opt("id")));
                        break;
                    }
                }
            }
        }
        return intervalIds;
    }

    private static boolean scheduleAppliesToday(String scheduleName, int dayOfWeek) {
        String name = normalize(scheduleName);
        if (name.contains("monday - thursday") || name.contains("monday-thursday")) {
            return dayOfWeek >= Calendar.MONDAY && dayOfWeek <= Calendar.THURSDAY;
        }
        if (name.contains("monday - friday") || name.contains("monday-friday")) {
            return dayOfWeek >= Calendar.MONDAY && dayOfWeek <= Calendar.FRIDAY;
        }
        if (name.contains("friday")) {
            return dayOfWeek == Calendar.FRIDAY;
        }
        if (name.contains("saturday")) {
            return dayOfWeek == Calendar.SATURDAY;
        }
        if (name.contains("sunday")) {
            return dayOfWeek == Calendar.SUNDAY;
        }
        return true;
    }

    private static int timetableJourneySeconds(JSONObject journey) {
        return journey.optInt("hour", 0) * 60 * 60 + journey.optInt("minute", 0) * 60;
    }

    private static int secondsFromMidnight(Calendar calendar) {
        return calendar.get(Calendar.HOUR_OF_DAY) * 60 * 60
                + calendar.get(Calendar.MINUTE) * 60
                + calendar.get(Calendar.SECOND);
    }

    static final class ArrivalResult {
        final int seconds;
        final String etaText;
        final String destinationLabel;
        final String liveAdvertisedLabel;
        final boolean platformFallback;
        final boolean destinationIsStation;

        ArrivalResult(String etaText, String destinationLabel, String liveAdvertisedLabel, boolean platformFallback, boolean destinationIsStation) {
            this(-1, etaText, destinationLabel, liveAdvertisedLabel, platformFallback, destinationIsStation);
        }

        ArrivalResult(int seconds, String etaText, String destinationLabel, String liveAdvertisedLabel, boolean platformFallback, boolean destinationIsStation) {
            this.seconds = seconds;
            this.etaText = etaText;
            this.destinationLabel = destinationLabel == null ? "" : destinationLabel;
            this.liveAdvertisedLabel = liveAdvertisedLabel == null ? "" : liveAdvertisedLabel;
            this.platformFallback = platformFallback;
            this.destinationIsStation = destinationIsStation;
        }

    }

    private static final class ArrivalCandidate {
        final int seconds;
        final String destinationLabel;
        final String liveAdvertisedLabel;
        final boolean platformFallback;
        final boolean destinationIsStation;

        ArrivalCandidate(int seconds, String destinationLabel, String liveAdvertisedLabel, boolean platformFallback, boolean destinationIsStation) {
            this.seconds = seconds;
            this.destinationLabel = destinationLabel;
            this.liveAdvertisedLabel = liveAdvertisedLabel;
            this.platformFallback = platformFallback;
            this.destinationIsStation = destinationIsStation;
        }
    }

    private static final class MatchResult {
        final boolean matches;
        final boolean platformFallback;

        MatchResult(boolean matches, boolean platformFallback) {
            this.matches = matches;
            this.platformFallback = platformFallback;
        }
    }

    private static String normalize(String value) {
        return value == null ? "" : value.toLowerCase().replace("&amp;", "&");
    }

    private static String get(String address) throws Exception {
        HttpURLConnection connection = (HttpURLConnection) new URL(address).openConnection();
        connection.setConnectTimeout(8000);
        connection.setReadTimeout(8000);
        connection.setRequestMethod("GET");
        connection.setRequestProperty("User-Agent", "tube-widget/1.0");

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

    private static String encode(String value) throws Exception {
        return URLEncoder.encode(value == null ? "" : value, StandardCharsets.UTF_8.name());
    }

    private static String encodePath(String value) throws Exception {
        return encode(value).replace("+", "%20");
    }
}
