package com.example.tubewidget;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

final class WidgetSettings {
    static final String DEFAULT_DIRECTION = "inbound";
    static final int MAX_WATCHES = 3;
    static final String ETA_FORMAT_ROUNDED = "rounded";
    static final String ETA_FORMAT_CLOCK = "clock";

    private static final String PREFS = "tube_widget_settings";
    private static final String STATION = "station";
    private static final String STATION_CODE = "station_code";
    private static final String STOP_POINT_ID = "stop_point_id";
    private static final String LINE_ID = "line_id";
    private static final String LINE_LABEL = "line_label";
    private static final String BRANCH_FILTER = "branch_filter";
    private static final String DIRECTION = "direction";
    private static final String WATCHES = "watches";
    private static final String LAST_TEXT = "last_text";
    private static final String LAST_UPDATED_TEXT = "last_updated_text";
    private static final String ETA_FORMAT = "eta_format";

    private WidgetSettings() {
    }

    static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static String apiKey(Context context) {
        return BuildConfig.TFL_API_KEY;
    }

    static String stopPointId(Context context) {
        return prefs(context).getString(STOP_POINT_ID, "940GZZLUBXN");
    }

    static String station(Context context) {
        return prefs(context).getString(STATION, "Brixton");
    }

    static String stationCode(Context context) {
        String saved = prefs(context).getString(STATION_CODE, "");
        if (saved != null && !saved.trim().isEmpty()) {
            return saved;
        }
        return stationCodeFor(context, stopPointId(context), station(context));
    }

    static String lineId(Context context) {
        return prefs(context).getString(LINE_ID, "victoria");
    }

    static String lineLabel(Context context) {
        return prefs(context).getString(LINE_LABEL, "Victoria");
    }

    static String branchFilter(Context context) {
        return prefs(context).getString(BRANCH_FILTER, "");
    }

    static String direction(Context context) {
        return prefs(context).getString(DIRECTION, DEFAULT_DIRECTION);
    }

    static String lastText(Context context) {
        return prefs(context).getString(LAST_TEXT, TflClient.NO_ARRIVAL_TEXT);
    }

    static List<String> lastTexts(Context context) {
        String text = lastText(context);
        if (text.trim().startsWith("[")) {
            try {
                JSONArray array = new JSONArray(text);
                List<String> values = new ArrayList<>();
                for (int i = 0; i < array.length() && values.size() < MAX_WATCHES; i++) {
                    values.add(array.optString(i, TflClient.NO_ARRIVAL_TEXT));
                }
                return values;
            } catch (Exception ignored) {
                // Fall back to the legacy single value below.
            }
        }
        return Collections.singletonList(text);
    }

    static String lastUpdatedText(Context context) {
        return prefs(context).getString(LAST_UPDATED_TEXT, "Updated --:--");
    }

    static String etaFormat(Context context) {
        String value = prefs(context).getString(ETA_FORMAT, ETA_FORMAT_ROUNDED);
        return ETA_FORMAT_CLOCK.equals(value) ? ETA_FORMAT_CLOCK : ETA_FORMAT_ROUNDED;
    }

    static void saveEtaFormat(Context context, String etaFormat) {
        prefs(context).edit()
                .putString(ETA_FORMAT, ETA_FORMAT_CLOCK.equals(etaFormat) ? ETA_FORMAT_CLOCK : ETA_FORMAT_ROUNDED)
                .commit();
    }

    static void save(Context context, String station, String stopPointId, RouteOption routeOption) {
        saveWatches(context, Collections.singletonList(new WidgetWatch(
                station,
                stationCodeFor(context, stopPointId, station),
                stopPointId,
                routeOption)));
    }

    static void saveWatches(Context context, List<WidgetWatch> watches) {
        saveWatches(context, watches, false);
    }

    static boolean saveWatchesImmediately(Context context, List<WidgetWatch> watches) {
        return saveWatches(context, watches, true);
    }

    private static boolean saveWatches(Context context, List<WidgetWatch> watches, boolean immediately) {
        JSONArray array = new JSONArray();
        WidgetWatch first = null;
        for (WidgetWatch watch : watches) {
            if (watch == null || !watch.isValid() || array.length() >= MAX_WATCHES) {
                continue;
            }
            if (first == null) {
                first = watch;
            }
            JSONObject item = new JSONObject();
            try {
                item.put("station", watch.station);
                item.put("stationCode", watch.stationCode);
                item.put("stopPointId", watch.stopPointId);
                item.put("lineId", watch.lineId);
                item.put("lineLabel", watch.lineLabel);
                item.put("direction", watch.direction);
                item.put("branchFilter", watch.branchFilter);
                item.put("platformFilter", watch.platformFilter);
                item.put("destinationFilter", watch.destinationFilter);
                array.put(item);
            } catch (Exception ignored) {
                // JSONObject with local strings should not fail, but skip if it ever does.
            }
        }

        if (first == null) {
            return false;
        }

        SharedPreferences.Editor editor = prefs(context).edit()
                .putString(WATCHES, array.toString())
                .putString(STATION, first.station)
                .putString(STATION_CODE, first.stationCode)
                .putString(STOP_POINT_ID, first.stopPointId)
                .putString(LINE_ID, first.lineId)
                .putString(LINE_LABEL, first.lineLabel)
                .putString(BRANCH_FILTER, first.branchFilter)
                .putString(DIRECTION, first.direction);

        if (immediately) {
            return editor.commit();
        }
        editor.apply();
        return true;
    }

    static List<WidgetWatch> watches(Context context) {
        String json = prefs(context).getString(WATCHES, "");
        if (json != null && !json.trim().isEmpty()) {
            try {
                JSONArray array = new JSONArray(json);
                List<WidgetWatch> watches = new ArrayList<>();
                for (int i = 0; i < array.length() && watches.size() < MAX_WATCHES; i++) {
                    JSONObject item = array.getJSONObject(i);
                    String station = item.optString("station", "");
                    String stopPointId = item.optString("stopPointId", "");
                    WidgetWatch watch = new WidgetWatch(
                            station,
                            stationCodeOrLookup(context, item.optString("stationCode", ""), stopPointId, station),
                            stopPointId,
                            item.optString("lineId", ""),
                            item.optString("lineLabel", ""),
                            item.optString("direction", DEFAULT_DIRECTION),
                            item.optString("branchFilter", ""),
                            item.optString("platformFilter", ""),
                            item.optString("destinationFilter", ""));
                    if (watch.isValid()) {
                        watches.add(watch);
                    }
                }
                if (!watches.isEmpty()) {
                    return watches;
                }
            } catch (Exception ignored) {
                // Legacy preferences below are still enough to render the widget.
            }
        }

        return Collections.singletonList(new WidgetWatch(
                station(context),
                stationCode(context),
                stopPointId(context),
                lineId(context),
                lineLabel(context),
                direction(context),
                branchFilter(context),
                "",
                ""));
    }

    private static String stationCodeOrLookup(Context context, String savedCode, String stopPointId, String station) {
        if (savedCode != null && !savedCode.trim().isEmpty()) {
            return savedCode.trim();
        }
        return stationCodeFor(context, stopPointId, station);
    }

    private static String stationCodeFor(Context context, String stopPointId, String station) {
        try {
            return StaticStationRepository.get(context).stationCodeFor(stopPointId, station);
        } catch (Exception ignored) {
            return "";
        }
    }

    static void saveLastText(Context context, String text) {
        prefs(context).edit().putString(LAST_TEXT, text).apply();
    }

    static void saveLastResult(Context context, String text, String updatedText) {
        prefs(context).edit()
                .putString(LAST_TEXT, text)
                .putString(LAST_UPDATED_TEXT, updatedText)
                .apply();
    }

    static void saveLastResults(Context context, List<String> texts, String updatedText) {
        JSONArray array = new JSONArray();
        for (String text : texts) {
            if (array.length() >= MAX_WATCHES) {
                break;
            }
            array.put(text == null ? TflClient.NO_ARRIVAL_TEXT : text);
        }
        saveLastResult(context, array.toString(), updatedText);
    }
}
