package com.example.tubewidget;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.os.Bundle;
import android.view.View;
import android.widget.RemoteViews;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class TubeWidgetProvider extends AppWidgetProvider {
    static final String ACTION_REFRESH = "com.example.tubewidget.REFRESH";
    private static final int DEFAULT_ETA_BITMAP_WIDTH = 1200;
    private static final int ETA_BITMAP_HEIGHT = 300;
    private static final int MIN_ETA_BITMAP_WIDTH = 1100;
    private static final int MAX_ETA_BITMAP_WIDTH = 1800;
    private static final int DEFAULT_WIDGET_WIDTH_DP = 320;
    private static final int DISPLAY_IMAGE_HEIGHT_DP = 118;
    private static final float DISPLAY_MARGIN = 22f;
    private static final float FIRST_ROW_Y = 48f;
    private static final float BOARD_ROW_HEIGHT = 88f;
    private static final float ETA_UNIT_GAP = 24f;
    private static final float ETA_COLUMN_GAP = 28f;
    private static final float INDEX_CODE_GAP = 34f;
    private static final float CODE_ROUTE_GAP = 46f;
    private static final float DOT_STEP = 7.2f;
    private static final float ROW_STEP = 10.8f;
    private static final float DOT_WIDTH = 5.9f;
    private static final float DOT_HEIGHT = 9.2f;
    private static final float CHAR_GAP = 1f;
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();

    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        for (int appWidgetId : appWidgetIds) {
            render(context, appWidgetManager, appWidgetId, WidgetSettings.lastTexts(context), WidgetSettings.lastUpdatedText(context));
        }
        refresh(context);
    }

    @Override
    public void onAppWidgetOptionsChanged(
            Context context,
            AppWidgetManager appWidgetManager,
            int appWidgetId,
            Bundle newOptions) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions);
        render(context, appWidgetManager, appWidgetId, WidgetSettings.lastTexts(context), WidgetSettings.lastUpdatedText(context));
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        super.onReceive(context, intent);
        if (ACTION_REFRESH.equals(intent.getAction())) {
            showAll(context, loadingTexts(context), WidgetSettings.lastUpdatedText(context));
            refresh(context);
        }
    }

    static void refresh(Context context) {
        Context appContext = context.getApplicationContext();
        EXECUTOR.execute(() -> {
            List<WidgetWatch> watches = WidgetSettings.watches(appContext);
            List<String> texts = new ArrayList<>();
            List<String> routeLabels = new ArrayList<>();
            for (WidgetWatch watch : watches) {
                try {
                    TflClient.ArrivalResult result = TflClient.fetchNextArrival(
                            watch.lineId,
                            watch.stopPointId,
                            watch.direction,
                            WidgetSettings.apiKey(appContext),
                            watch.branchFilter,
                            platformFilter(appContext, watch),
                            destinationFilter(appContext, watch),
                            watch.station,
                            timetableToStopPointId(appContext, watch),
                            timetableViaStopPointId(appContext, watch));
                    texts.add(etaTextForDisplay(result, WidgetSettings.etaFormat(appContext)));
                    routeLabels.add(routeLabelForResult(watch, result));
                } catch (Exception exception) {
                    texts.add("!");
                    routeLabels.add(watch.lineLabel);
                }
            }
            String updatedText = "Updated " + new SimpleDateFormat("HH:mm", Locale.UK).format(new Date());
            WidgetSettings.saveLastResults(appContext, texts, updatedText);
            showAll(appContext, texts, routeLabels, updatedText);
        });
    }

    private static void showAll(Context context, List<String> texts, String updatedText) {
        showAll(context, texts, null, updatedText);
    }

    private static void showAll(Context context, List<String> texts, List<String> routeLabels, String updatedText) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        ComponentName component = new ComponentName(context, TubeWidgetProvider.class);
        int[] ids = manager.getAppWidgetIds(component);
        for (int id : ids) {
            render(context, manager, id, texts, routeLabels, updatedText);
        }
    }

    private static void render(Context context, AppWidgetManager manager, int appWidgetId, List<String> texts, String updatedText) {
        render(context, manager, appWidgetId, texts, null, updatedText);
    }

    private static void render(Context context, AppWidgetManager manager, int appWidgetId, List<String> texts, List<String> routeLabels, String updatedText) {
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_tube);
        views.setTextViewText(R.id.eta_text, texts.isEmpty() ? TflClient.NO_ARRIVAL_TEXT : texts.get(0));
        int bitmapWidth = bitmapWidthForOptions(manager.getAppWidgetOptions(appWidgetId));
        views.setImageViewBitmap(R.id.eta_image, renderEtaBitmap(WidgetSettings.watches(context), texts, routeLabels, bitmapWidth));
        views.setViewVisibility(R.id.eta_image, View.VISIBLE);
        views.setViewVisibility(R.id.eta_text, View.GONE);
        views.setViewVisibility(R.id.line_text, View.GONE);
        views.setTextViewText(R.id.updated_text, updatedText);
        views.setOnClickPendingIntent(R.id.widget_root, refreshIntent(context));
        manager.updateAppWidget(appWidgetId, views);
    }

    static Bitmap renderEtaBitmap(List<WidgetWatch> watches, List<String> texts, int width) {
        return renderEtaBitmap(watches, texts, null, width);
    }

    static Bitmap renderEtaBitmap(List<WidgetWatch> watches, List<String> texts, List<String> routeLabels, int width) {
        int height = ETA_BITMAP_HEIGHT;
        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        canvas.drawColor(Color.TRANSPARENT);

        Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        glowPaint.setColor(Color.argb(90, 251, 124, 0));

        Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        dotPaint.setColor(Color.rgb(251, 124, 0));

        int rows = Math.min(WidgetSettings.MAX_WATCHES, watches.size());
        float stationCodeColumnWidth = stationCodeColumnWidth(watches, rows);
        for (int i = 0; i < rows; i++) {
            WidgetWatch watch = watches.get(i);
            String etaText = etaText(i < texts.size() ? texts.get(i) : TflClient.NO_ARRIVAL_TEXT);
            float startY = FIRST_ROW_Y + i * BOARD_ROW_HEIGHT;

            String routeLabel = routeLabels != null && i < routeLabels.size() && routeLabels.get(i) != null
                    ? routeLabels.get(i)
                    : watch.lineLabel;
            drawBoardRow(canvas, i + 1, watch, routeLabel, etaText, width, stationCodeColumnWidth, startY, glowPaint, dotPaint);
            drawEtaText(canvas, etaText, width, startY, glowPaint, dotPaint);
        }
        return bitmap;
    }

    private static void drawBoardRow(
            Canvas canvas,
            int index,
            WidgetWatch watch,
            String routeLabel,
            String etaText,
            int bitmapWidth,
            float stationCodeColumnWidth,
            float startY,
            Paint glowPaint,
            Paint dotPaint) {
        String indexText = String.valueOf(index);
        String stationCode = watch.stationCode;
        String route = routeTextForRow(routeLabel, etaText, bitmapWidth, stationCodeColumnWidth);

        drawDotText(canvas, indexText, stationStartX(), startY, glowPaint, dotPaint);
        drawDotText(canvas, stationCode, stationCodeStartX(), startY, glowPaint, dotPaint);
        drawDotText(canvas, route, routeStartX(stationCodeColumnWidth), startY, glowPaint, dotPaint);
    }

    private static void drawEtaText(Canvas canvas, String etaText, int width, float startY, Paint glowPaint, Paint dotPaint) {
        String number = etaNumberText(etaText);
        String unit = etaUnitText(etaText);
        if (number.isEmpty() || unit.isEmpty()) {
            drawDotText(canvas, etaText, etaStartX(etaText, width), startY, glowPaint, dotPaint);
            return;
        }

        drawDotText(canvas, number, etaNumberStartX(number, width), startY, glowPaint, dotPaint);
        drawDotText(canvas, unit, etaUnitStartX(width), startY, glowPaint, dotPaint);
    }

    private static void drawDotText(Canvas canvas, String displayText, float startX, float startY, Paint glowPaint, Paint dotPaint) {
        float cursor = 0f;

        for (int i = 0; i < displayText.length(); i++) {
            String[] glyph = dotGlyph(displayText.charAt(i));
            if (glyph == null) {
                cursor += 3f + CHAR_GAP;
                continue;
            }

            for (int row = 0; row < glyph.length; row++) {
                String line = glyph[row];
                for (int col = 0; col < line.length(); col++) {
                    if (line.charAt(col) == '1') {
                        float x = startX + (cursor + col) * DOT_STEP;
                        float y = startY + row * ROW_STEP;
                        canvas.drawRoundRect(
                                x - DOT_WIDTH / 2f - 1.2f,
                                y - DOT_HEIGHT / 2f - 1.2f,
                                x + DOT_WIDTH / 2f + 1.2f,
                                y + DOT_HEIGHT / 2f + 1.2f,
                                1.2f,
                                1.2f,
                                glowPaint);
                        canvas.drawRoundRect(
                                x - DOT_WIDTH / 2f,
                                y - DOT_HEIGHT / 2f,
                                x + DOT_WIDTH / 2f,
                                y + DOT_HEIGHT / 2f,
                                0.8f,
                                0.8f,
                                dotPaint);
                    }
                }
            }
            cursor += glyph[0].length() + CHAR_GAP;
        }
    }

    static String displayText(String routeLabel, String text) {
        String etaText = etaText(text);
        return routeDisplayText(routeLabel, etaText) + " " + etaText;
    }

    private static String etaText(String text) {
        String etaText = text == null ? TflClient.NO_ARRIVAL_TEXT : text.trim();
        if (etaText.isEmpty()) {
            etaText = TflClient.NO_ARRIVAL_TEXT;
        }
        return etaText;
    }

    private static String etaNumberText(String etaText) {
        String[] parts = etaText.trim().split("\\s+");
        if (parts.length == 2 && parts[0].matches("\\d+") && (parts[1].startsWith("min") || parts[1].startsWith("sec"))) {
            return parts[0];
        }
        return "";
    }

    private static String etaUnitText(String etaText) {
        String[] parts = etaText.trim().split("\\s+");
        if (parts.length == 2 && parts[0].matches("\\d+") && (parts[1].startsWith("min") || parts[1].startsWith("sec"))) {
            return parts[1];
        }
        return "";
    }

    static String routeDisplayText(String routeLabel, String etaText) {
        return routeDisplayText(routeLabel, etaText, DEFAULT_ETA_BITMAP_WIDTH);
    }

    static String routeDisplayText(String routeLabel, String etaText, int bitmapWidth) {
        return trimLeftText(routeLabel, etaText, bitmapWidth);
    }

    static String rowDisplayText(int index, WidgetWatch watch, String etaText, int bitmapWidth) {
        return rowDisplayText(index, watch, etaText, bitmapWidth, displayPixelWidth(watch.stationCode));
    }

    static String rowDisplayText(int index, WidgetWatch watch, String etaText, int bitmapWidth, float stationCodeColumnWidth) {
        String station = watch.stationCode;
        String route = watch.lineLabel == null ? "" : watch.lineLabel.trim();
        String routeText = trimRouteText(route, routeTextMaxPixels(etaText, bitmapWidth, stationCodeColumnWidth));
        return index + " " + station + " " + routeText;
    }

    private static String trimLeftText(String label, String etaText, int bitmapWidth) {
        String route = label == null ? "" : label.trim();
        if (route.isEmpty()) {
            route = "Line";
        }

        float maxPixels = leftTextMaxPixels(etaText, bitmapWidth);
        if (displayPixelWidth(route) <= maxPixels) {
            return route;
        }

        String trimmedRoute = route;
        while (trimmedRoute.length() > 1
                && displayPixelWidth(trimmedRoute + ".") > maxPixels) {
            trimmedRoute = trimmedRoute.substring(0, trimmedRoute.length() - 1).trim();
        }
        return trimmedRoute + ".";
    }

    private static float leftTextMaxPixels(String etaText, int bitmapWidth) {
        return etaColumnStartX(etaText, bitmapWidth) - DISPLAY_MARGIN - ETA_COLUMN_GAP;
    }

    static String routeTextForRow(String routeLabel, String etaText, int bitmapWidth, float stationCodeColumnWidth) {
        String route = routeLabel == null ? "" : routeLabel.trim();
        if (route.isEmpty()) {
            route = "Line";
        }
        return trimRouteText(route, routeTextMaxPixels(etaText, bitmapWidth, stationCodeColumnWidth));
    }

    private static String trimRouteText(String route, float maxPixels) {
        if (displayPixelWidth(route) <= maxPixels) {
            return route;
        }

        String trimmedRoute = route;
        while (trimmedRoute.length() > 1
                && displayPixelWidth(trimmedRoute + ".") > maxPixels) {
            trimmedRoute = trimmedRoute.substring(0, trimmedRoute.length() - 1).trim();
        }
        return trimmedRoute + ".";
    }

    private static float routeTextMaxPixels(String etaText, int bitmapWidth, float stationCodeColumnWidth) {
        return etaColumnStartX(etaText, bitmapWidth)
                - routeStartX(stationCodeColumnWidth)
                - ETA_COLUMN_GAP;
    }

    static float stationCodeStartX() {
        return stationStartX() + displayPixelWidth("9") + INDEX_CODE_GAP;
    }

    static float routeStartX(float stationCodeColumnWidth) {
        return stationCodeStartX() + stationCodeColumnWidth + CODE_ROUTE_GAP;
    }

    private static float stationCodeColumnWidth(List<WidgetWatch> watches, int rows) {
        float max = 1f;
        for (int i = 0; i < rows; i++) {
            max = Math.max(max, displayPixelWidth(watches.get(i).stationCode));
        }
        return max;
    }

    private static List<String> loadingTexts(Context context) {
        List<String> loading = new ArrayList<>();
        for (int i = 0; i < WidgetSettings.watches(context).size(); i++) {
            loading.add("...");
        }
        return loading;
    }

    private static String platformFilter(Context context, WidgetWatch watch) {
        try {
            for (RouteOption option : StaticStationRepository.get(context).routeOptionsForStation(watch.stopPointId)) {
                if (sameSavedRoute(option, watch) && !option.platformFilter.isEmpty()) {
                    return option.platformFilter;
                }
            }
        } catch (Exception ignored) {
            // Platform direction is a fallback hint; branch/destination filtering still works without it.
        }
        return watch.platformFilter;
    }

    private static String destinationFilter(Context context, WidgetWatch watch) {
        try {
            for (RouteOption option : StaticStationRepository.get(context).routeOptionsForStation(watch.stopPointId)) {
                if (sameSavedRoute(option, watch) && !option.destinationFilter.isEmpty()) {
                    return option.destinationFilter;
                }
            }
        } catch (Exception ignored) {
            // Destination filters make short workings nicer, but exact branch matching still works.
        }
        return watch.destinationFilter;
    }

    private static String timetableToStopPointId(Context context, WidgetWatch watch) {
        String finalDestination = lastFilterToken(destinationFilter(context, watch));
        return resolveStaticStationId(context, finalDestination);
    }

    private static String timetableViaStopPointId(Context context, WidgetWatch watch) {
        if (watch.branchFilter.isEmpty()) {
            return "";
        }

        for (String token : watch.branchFilter.split("\\|")) {
            String stopPointId = resolveStaticStationId(context, token);
            if (!stopPointId.isEmpty()) {
                return stopPointId;
            }
        }
        return "";
    }

    private static String lastFilterToken(String filter) {
        String lastToken = "";
        if (filter == null) {
            return "";
        }
        for (String token : filter.split("\\|")) {
            String trimmed = token.trim();
            if (!trimmed.isEmpty()) {
                lastToken = trimmed;
            }
        }
        return lastToken;
    }

    private static String resolveStaticStationId(Context context, String stationName) {
        if (stationName == null || stationName.trim().isEmpty()) {
            return "";
        }
        try {
            return StaticStationRepository.get(context).resolveStationId(stationName);
        } catch (Exception ignored) {
            return "";
        }
    }

    private static String etaTextForDisplay(TflClient.ArrivalResult result, String etaFormat) {
        if (result.seconds < 0) {
            return result.etaText;
        }
        return TflClient.formatEtaText(result.seconds, etaFormat);
    }

    private static boolean sameSavedRoute(RouteOption option, WidgetWatch watch) {
        return option.lineId.equals(watch.lineId)
                && option.direction.equals(watch.direction)
                && option.branchFilter.equals(watch.branchFilter)
                && (option.widgetLabel.equals(watch.lineLabel) || option.label.equals(watch.lineLabel));
    }

    static String routeLabelForResult(WidgetWatch watch, TflClient.ArrivalResult result) {
        if (!result.liveAdvertisedLabel.isEmpty()) {
            return result.liveAdvertisedLabel;
        }

        if (!result.platformFallback || result.destinationLabel.isEmpty() || result.destinationIsStation) {
            return watch.lineLabel;
        }

        return lineNameFromLabel(watch.lineLabel) + " to " + result.destinationLabel;
    }

    private static String lineNameFromLabel(String lineLabel) {
        String label = lineLabel == null ? "" : lineLabel.trim();
        int toIndex = label.indexOf(" to ");
        if (toIndex > 0) {
            return label.substring(0, toIndex).trim();
        }
        int viaIndex = label.indexOf(" via ");
        if (viaIndex > 0) {
            return label.substring(0, viaIndex).trim();
        }
        String[] directionSuffixes = {
                " Northbound",
                " Southbound",
                " Eastbound",
                " Westbound",
                " Clockwise",
                " Anti-clockwise",
                " Anticlockwise"
        };
        for (String suffix : directionSuffixes) {
            if (label.endsWith(suffix)) {
                return label.substring(0, label.length() - suffix.length()).trim();
            }
        }
        return label.isEmpty() ? "Line" : label;
    }

    static float displayPixelWidth(String text) {
        return (measureDotColumns(text, CHAR_GAP) - 1f) * DOT_STEP;
    }

    static float stationStartX() {
        return DISPLAY_MARGIN;
    }

    static float etaStartX(String etaText) {
        return etaStartX(etaText, DEFAULT_ETA_BITMAP_WIDTH);
    }

    static float etaStartX(String etaText, int bitmapWidth) {
        return bitmapWidth - DISPLAY_MARGIN - displayPixelWidth(etaText);
    }

    static float etaNumberStartX(String numberText, int bitmapWidth) {
        return etaNumberRightX(bitmapWidth) - displayPixelWidth(numberText);
    }

    static float etaUnitStartX(int bitmapWidth) {
        return bitmapWidth - DISPLAY_MARGIN - Math.max(displayPixelWidth("mins"), displayPixelWidth("secs"));
    }

    static float etaIndicatorStartX(int bitmapWidth) {
        return etaUnitStartX(bitmapWidth);
    }

    private static float etaNumberRightX(int bitmapWidth) {
        return etaUnitStartX(bitmapWidth) - ETA_UNIT_GAP;
    }

    static float etaColumnStartX(String etaText, int bitmapWidth) {
        if (etaNumberText(etaText).isEmpty() || etaUnitText(etaText).isEmpty()) {
            return etaStartX(etaText, bitmapWidth);
        }
        return etaNumberStartX("99", bitmapWidth);
    }

    static float etaRightEdge(String etaText) {
        return etaStartX(etaText) + displayPixelWidth(etaText);
    }

    static float bitmapAspectRatio() {
        return (float) DEFAULT_ETA_BITMAP_WIDTH / (float) ETA_BITMAP_HEIGHT;
    }

    static int bitmapWidthForDp(int widgetWidthDp) {
        int safeWidgetWidthDp = widgetWidthDp > 0 ? widgetWidthDp : DEFAULT_WIDGET_WIDTH_DP;
        float aspectRatio = (float) safeWidgetWidthDp / (float) DISPLAY_IMAGE_HEIGHT_DP;
        int width = Math.round(ETA_BITMAP_HEIGHT * aspectRatio);
        return Math.max(MIN_ETA_BITMAP_WIDTH, Math.min(MAX_ETA_BITMAP_WIDTH, width));
    }

    private static int bitmapWidthForOptions(Bundle options) {
        if (options == null) {
            return bitmapWidthForDp(DEFAULT_WIDGET_WIDTH_DP);
        }
        int maxWidth = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 0);
        int minWidth = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0);
        return bitmapWidthForDp(Math.max(maxWidth, minWidth));
    }

    private static float measureDotColumns(String text, float charGap) {
        float columns = 0f;
        for (int i = 0; i < text.length(); i++) {
            String[] glyph = dotGlyph(text.charAt(i));
            columns += (glyph == null ? 3f : glyph[0].length()) + charGap;
        }
        return Math.max(1f, columns - charGap);
    }

    private static String[] dotGlyph(char value) {
        switch (value) {
            case 'A':
                return new String[]{"01110", "10001", "10001", "11111", "10001", "10001", "10001"};
            case 'B':
                return new String[]{"11110", "10001", "10001", "11110", "10001", "10001", "11110"};
            case 'C':
                return new String[]{"01111", "10000", "10000", "10000", "10000", "10000", "01111"};
            case 'D':
                return new String[]{"11110", "10001", "10001", "10001", "10001", "10001", "11110"};
            case 'E':
                return new String[]{"11111", "10000", "10000", "11110", "10000", "10000", "11111"};
            case 'F':
                return new String[]{"11111", "10000", "10000", "11110", "10000", "10000", "10000"};
            case 'G':
                return new String[]{"01111", "10000", "10000", "10011", "10001", "10001", "01111"};
            case 'H':
                return new String[]{"10001", "10001", "10001", "11111", "10001", "10001", "10001"};
            case 'I':
                return new String[]{"11111", "00100", "00100", "00100", "00100", "00100", "11111"};
            case 'J':
                return new String[]{"00111", "00010", "00010", "00010", "00010", "10010", "01100"};
            case 'K':
                return new String[]{"10001", "10010", "10100", "11000", "10100", "10010", "10001"};
            case 'L':
                return new String[]{"10000", "10000", "10000", "10000", "10000", "10000", "11111"};
            case 'M':
                return new String[]{"10001", "11011", "10101", "10101", "10001", "10001", "10001"};
            case 'N':
                return new String[]{"10001", "11001", "10101", "10011", "10001", "10001", "10001"};
            case 'O':
                return new String[]{"01110", "10001", "10001", "10001", "10001", "10001", "01110"};
            case 'P':
                return new String[]{"11110", "10001", "10001", "11110", "10000", "10000", "10000"};
            case 'Q':
                return new String[]{"01110", "10001", "10001", "10001", "10101", "10010", "01101"};
            case 'R':
                return new String[]{"11110", "10001", "10001", "11110", "10100", "10010", "10001"};
            case 'S':
                return new String[]{"01111", "10000", "10000", "01110", "00001", "00001", "11110"};
            case 'T':
                return new String[]{"11111", "00100", "00100", "00100", "00100", "00100", "00100"};
            case 'U':
                return new String[]{"10001", "10001", "10001", "10001", "10001", "10001", "01110"};
            case 'V':
                return new String[]{"10001", "10001", "10001", "10001", "10001", "01010", "00100"};
            case 'W':
                return new String[]{"10001", "10001", "10001", "10101", "10101", "10101", "01010"};
            case 'X':
                return new String[]{"10001", "10001", "01010", "00100", "01010", "10001", "10001"};
            case 'Y':
                return new String[]{"10001", "10001", "01010", "00100", "00100", "00100", "00100"};
            case 'Z':
                return new String[]{"11111", "00001", "00010", "00100", "01000", "10000", "11111"};
            case '0':
                return new String[]{"01110", "10001", "10011", "10101", "11001", "10001", "01110"};
            case '1':
                return new String[]{"00100", "01100", "00100", "00100", "00100", "00100", "01110"};
            case '2':
                return new String[]{"01110", "10001", "00001", "00010", "00100", "01000", "11111"};
            case '3':
                return new String[]{"11110", "00001", "00001", "01110", "00001", "00001", "11110"};
            case '4':
                return new String[]{"00010", "00110", "01010", "10010", "11111", "00010", "00010"};
            case '5':
                return new String[]{"11111", "10000", "10000", "11110", "00001", "00001", "11110"};
            case '6':
                return new String[]{"01110", "10000", "10000", "11110", "10001", "10001", "01110"};
            case '7':
                return new String[]{"11111", "00001", "00010", "00100", "01000", "01000", "01000"};
            case '8':
                return new String[]{"01110", "10001", "10001", "01110", "10001", "10001", "01110"};
            case '9':
                return new String[]{"01110", "10001", "10001", "01111", "00001", "00001", "01110"};
            case 'm':
                return new String[]{"00000", "00000", "11010", "10101", "10101", "10101", "10101"};
            case 'i':
                return new String[]{"010", "000", "110", "010", "010", "010", "111"};
            case 'n':
                return new String[]{"00000", "00000", "11110", "10001", "10001", "10001", "10001"};
            case 's':
                return new String[]{"00000", "00000", "01111", "10000", "01110", "00001", "11110"};
            case 'd':
                return new String[]{"00001", "00001", "01111", "10001", "10001", "10001", "01111"};
            case 'u':
                return new String[]{"00000", "00000", "10001", "10001", "10001", "10011", "01101"};
            case 'e':
                return new String[]{"00000", "00000", "01110", "10001", "11111", "10000", "01110"};
            case 'a':
                return new String[]{"00000", "00000", "01110", "00001", "01111", "10001", "01111"};
            case 'b':
                return new String[]{"10000", "10000", "11110", "10001", "10001", "10001", "11110"};
            case 'c':
                return new String[]{"00000", "00000", "01111", "10000", "10000", "10000", "01111"};
            case 'f':
                return new String[]{"00111", "01000", "01000", "11100", "01000", "01000", "01000"};
            case 'g':
                return new String[]{"00000", "00000", "01111", "10001", "01111", "00001", "11110"};
            case 'h':
                return new String[]{"10000", "10000", "11110", "10001", "10001", "10001", "10001"};
            case 'j':
                return new String[]{"00010", "00000", "00110", "00010", "00010", "10010", "01100"};
            case 'k':
                return new String[]{"10000", "10010", "10100", "11000", "10100", "10010", "10001"};
            case 'l':
                return new String[]{"01100", "00100", "00100", "00100", "00100", "00100", "01110"};
            case 'o':
                return new String[]{"00000", "00000", "01110", "10001", "10001", "10001", "01110"};
            case 'p':
                return new String[]{"00000", "00000", "11110", "10001", "11110", "10000", "10000"};
            case 'q':
                return new String[]{"00000", "00000", "01111", "10001", "01111", "00001", "00001"};
            case 'r':
                return new String[]{"00000", "00000", "10111", "11000", "10000", "10000", "10000"};
            case 't':
                return new String[]{"01000", "01000", "11100", "01000", "01000", "01000", "00111"};
            case 'v':
                return new String[]{"00000", "00000", "10001", "10001", "10001", "01010", "00100"};
            case 'w':
                return new String[]{"00000", "00000", "10001", "10001", "10101", "10101", "01010"};
            case 'x':
                return new String[]{"00000", "00000", "10001", "01010", "00100", "01010", "10001"};
            case 'y':
                return new String[]{"00000", "00000", "10001", "10001", "01111", "00001", "11110"};
            case 'z':
                return new String[]{"00000", "00000", "11111", "00010", "00100", "01000", "11111"};
            case '&':
                return new String[]{"01100", "10010", "10100", "01000", "10101", "10010", "01101"};
            case '+':
                return new String[]{"000", "010", "010", "111", "010", "010", "000"};
            case '-':
                return new String[]{"000", "000", "000", "111", "000", "000", "000"};
            case ':':
                return new String[]{"0", "0", "1", "0", "1", "0", "0"};
            case '!':
                return new String[]{"1", "1", "1", "1", "1", "0", "1"};
            case '.':
                return new String[]{"0", "0", "0", "0", "0", "0", "1"};
            default:
                return null;
        }
    }

    private static PendingIntent refreshIntent(Context context) {
        Intent intent = new Intent(context, TubeWidgetProvider.class);
        intent.setAction(ACTION_REFRESH);
        return PendingIntent.getBroadcast(
                context,
                0,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
}
