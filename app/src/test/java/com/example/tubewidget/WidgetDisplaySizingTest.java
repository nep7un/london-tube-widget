package com.example.tubewidget;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.HashSet;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class WidgetDisplaySizingTest {
    private static final float MAX_DISPLAY_PIXELS = 1156f;

    @Test
    public void allBundledRouteLabelsFitAfterTrimmingWhenNeeded() throws Exception {
        Set<String> routeLabels = routeLabels();

        int totalLength = 0;
        int maxLength = 0;
        for (String routeLabel : routeLabels) {
            totalLength += routeLabel.length();
            maxLength = Math.max(maxLength, routeLabel.length());

            assertFits(routeLabel, "1 min");
            assertFits(routeLabel, "5 mins");
            assertFits(routeLabel, "12 mins");
            assertFits(routeLabel, "45 secs");
            assertFits(routeLabel, "1:38");
            assertFits(routeLabel, "Due");
            assertFits(routeLabel, "...");
        }

        int averageLength = Math.round((float) totalLength / routeLabels.size());
        assertEquals("Average route label length should stay reasonable for 5x1 display", 24, averageLength);
        assertEquals("Longest bundled route label is known and should trim instead of crowding", 55, maxLength);
    }

    @Test
    public void longFutureRouteLabelsAreTrimmedButEtaIsKept() {
        String displayText = TubeWidgetProvider.displayText(
                "Extremely Long Future Experimental Line via Somewhere Impossible and Then Somewhere Else Again",
                "12 mins");

        String routeText = TubeWidgetProvider.routeDisplayText(
                "Extremely Long Future Experimental Line via Somewhere Impossible and Then Somewhere Else Again",
                "12 mins");

        assertTrue(routeText.endsWith("."));
        assertTrue(TubeWidgetProvider.displayPixelWidth(routeText) <= MAX_DISPLAY_PIXELS);
    }

    @Test
    public void stationCodesComeFromBundledStationIndex() throws Exception {
        assertEquals("Tw", station("Totteridge & Whetstone").getString("stationCode"));
    }

    @Test
    public void routeLabelKeepsDropdownToAndViaText() {
        assertEquals("Northern via Bank", TubeWidgetProvider.routeDisplayText("Northern via Bank", "2 mins"));
        assertTrue(TubeWidgetProvider.routeDisplayText("Northern via Charing X", "2 mins")
                .startsWith("Northern via Charing"));
        assertEquals("Central to Epping", TubeWidgetProvider.routeDisplayText("Central to Epping", "2 mins"));
        assertTrue(TubeWidgetProvider.routeDisplayText("Hammersmith & City to Barking", "2 mins")
                .startsWith("Hammersmith & City to"));
    }

    @Test
    public void routeLabelMeasuresPlusSignsFromLiveTfLText() {
        float withPlus = TubeWidgetProvider.displayPixelWidth("Piccadilly Heathrow T123 + 5");
        float withoutPlus = TubeWidgetProvider.displayPixelWidth("Piccadilly Heathrow T123 5");

        assertTrue("Plus sign should have a visible glyph width", withPlus > withoutPlus);
    }

    @Test
    public void etaDisplayMeasuresSecondsAndClockColon() {
        assertTrue("Singular seconds suffix should have visible width", TubeWidgetProvider.displayPixelWidth("1 sec") > 0f);
        assertTrue("Seconds suffix should have visible width", TubeWidgetProvider.displayPixelWidth("45 secs") > 0f);
        assertTrue("Nineteen seconds should have visible width", TubeWidgetProvider.displayPixelWidth("19 secs") > 0f);
        assertTrue("Clock colon should have visible width", TubeWidgetProvider.displayPixelWidth("1:38")
                > TubeWidgetProvider.displayPixelWidth("138"));
        assertEquals(1178f, TubeWidgetProvider.etaRightEdge("19 secs"), 0.01f);
        assertEquals(1178f, TubeWidgetProvider.etaRightEdge("1:38"), 0.01f);
    }

    @Test
    public void boardRowIncludesIndexStationAndDropdownRouteLabel() {
        WidgetWatch watch = new WidgetWatch(
                "Tottenham Court Road Underground Station",
                "Tcr",
                "940GZZLUTCR",
                "northern",
                "Northern via Charing X",
                "inbound",
                "charing cross",
                "",
                "");

        String row = TubeWidgetProvider.rowDisplayText(1, watch, "3 mins", 1200);

        assertTrue(row.startsWith("1 Tcr "));
        assertTrue("Row should not use a separator dash anymore", !row.contains(" - "));
        assertTrue(row.contains("Northern"));
        assertTrue(TubeWidgetProvider.displayPixelWidth(row) <= MAX_DISPLAY_PIXELS);
    }

    @Test
    public void generatedStationCodesIncludeReadableInitialsAndOverrides() throws Exception {
        assertEquals("Tcr", station("Tottenham Court Road").getString("stationCode"));
        assertEquals("Tw", station("Totteridge & Whetstone").getString("stationCode"));
        assertEquals("Bast", station("Baker Street").getString("stationCode"));
        assertEquals("Bost", station("Bond Street").getString("stationCode"));
    }

    @Test
    public void routeColumnUsesPixelWidthOfCurrentLongestStationCode() {
        WidgetWatch watch = new WidgetWatch(
                "Totteridge & Whetstone",
                "Tw",
                "940GZZLUTAW",
                "northern",
                "Northern via Charing X",
                "inbound",
                "charing cross",
                "",
                "");

        float twoLetterColumn = TubeWidgetProvider.displayPixelWidth("Tw");
        float threeLetterColumn = TubeWidgetProvider.displayPixelWidth("Tcr");

        assertTrue(TubeWidgetProvider.rowDisplayText(1, watch, "3 mins", 1200, threeLetterColumn)
                .startsWith("1 Tw "));
        assertTrue(TubeWidgetProvider.routeStartX(threeLetterColumn)
                > TubeWidgetProvider.routeStartX(twoLetterColumn));
    }

    @Test
    public void widgetRouteLabelShowsEarlyTerminatingDestinationWhenKnown() {
        WidgetWatch watch = new WidgetWatch(
                "Brixton",
                "Brix",
                "940GZZLUBXN",
                "victoria",
                "Victoria to Walthamstow Central",
                "outbound",
                "walthamstow central",
                "northbound",
                "");
        TflClient.ArrivalResult result = new TflClient.ArrivalResult("2 mins", "Seven Sisters", "", true, false);

        assertEquals("Victoria to Seven Sisters", TubeWidgetProvider.routeLabelForResult(watch, result));
    }

    @Test
    public void widgetRouteLabelStripsDirectionWhenLiveDestinationIsKnown() {
        WidgetWatch watch = new WidgetWatch(
                "Tottenham Court Road",
                "Tcr",
                "940GZZLUTCR",
                "northern",
                "Northern Northbound",
                "outbound",
                "",
                "northbound",
                "edgware|high barnet|mill hill east");
        TflClient.ArrivalResult result = new TflClient.ArrivalResult("3 mins", "Edgware", "", true, false);

        assertEquals("Northern to Edgware", TubeWidgetProvider.routeLabelForResult(watch, result));
    }

    @Test
    public void widgetRouteLabelUsesLiveAdvertisedTextWhenKnown() {
        WidgetWatch watch = new WidgetWatch(
                "Totteridge & Whetstone",
                "Tw",
                "940GZZLUTAW",
                "northern",
                "Northern to Tottenham Court Road",
                "inbound",
                "",
                "",
                "tottenham court road|charing cross|nine elms|battersea power station");
        TflClient.ArrivalResult result = new TflClient.ArrivalResult(
                "2 mins",
                "Battersea Power Station",
                "Northern Battersea via CX",
                true,
                false);

        assertEquals("Northern Battersea via CX", TubeWidgetProvider.routeLabelForResult(watch, result));
    }

    @Test
    public void stationCodesAreUniqueAcrossBundledStationIndex() throws Exception {
        Set<String> codes = new HashSet<>();
        JSONArray stations = index().getJSONArray("stations");
        int minLength = Integer.MAX_VALUE;
        int maxLength = 0;
        for (int i = 0; i < stations.length(); i++) {
            String stationName = stations.getJSONObject(i).getString("name");
            String code = stations.getJSONObject(i).getString("stationCode");
            minLength = Math.min(minLength, code.length());
            maxLength = Math.max(maxLength, code.length());

            assertTrue(stationName + " code should be compact: " + code, code.length() <= 6);
            assertTrue("Duplicate station code " + code + " for " + stationName, codes.add(code));
        }
        assertEquals(2, minLength);
        assertEquals(6, maxLength);
    }

    @Test
    public void uppercaseLettersUseDifferentMatrixWidthThanLowercase() {
        assertTrue(TubeWidgetProvider.displayPixelWidth("E") > 0f);
        assertTrue(TubeWidgetProvider.displayPixelWidth("I") > TubeWidgetProvider.displayPixelWidth("i"));
        assertEquals("Central to Epping", TubeWidgetProvider.routeDisplayText("Central to Epping", "1 min"));
    }

    @Test
    public void routeStartsAtLeftMarginAndEtaEndsAtRightMargin() {
        assertEquals(22f, TubeWidgetProvider.stationStartX(), 0.01f);

        float oneMinuteRight = TubeWidgetProvider.etaRightEdge("1 min");
        float twelveMinutesRight = TubeWidgetProvider.etaRightEdge("12 mins");
        float clockRight = TubeWidgetProvider.etaRightEdge("1:38");

        assertEquals(oneMinuteRight, twelveMinutesRight, 0.01f);
        assertEquals(oneMinuteRight, clockRight, 0.01f);
        assertEquals(1178f, oneMinuteRight, 0.01f);
    }

    @Test
    public void etaColumnAlignsNumbersAndUnitsAcrossRows() {
        float threeRight = TubeWidgetProvider.etaNumberStartX("3", 1200)
                + TubeWidgetProvider.displayPixelWidth("3");
        float twelveRight = TubeWidgetProvider.etaNumberStartX("12", 1200)
                + TubeWidgetProvider.displayPixelWidth("12");

        assertEquals(threeRight, twelveRight, 0.01f);
        assertEquals(
                1200f - 22f - Math.max(
                        TubeWidgetProvider.displayPixelWidth("mins"),
                        TubeWidgetProvider.displayPixelWidth("secs")),
                TubeWidgetProvider.etaUnitStartX(1200),
                0.01f);
    }

    @Test
    public void longRouteTextLeavesGapBeforeEtaColumnEvenForPlaceholderEta() {
        int bitmapWidth = TubeWidgetProvider.bitmapWidthForDp(1080);
        float stationCodeColumnWidth = TubeWidgetProvider.displayPixelWidth("Brix");

        String route = TubeWidgetProvider.routeTextForRow(
                "Victoria to Walthamstow Central",
                "...",
                bitmapWidth,
                stationCodeColumnWidth);

        float routeRight = TubeWidgetProvider.routeStartX(stationCodeColumnWidth)
                + TubeWidgetProvider.displayPixelWidth(route);
        assertTrue(routeRight < TubeWidgetProvider.etaColumnStartX("...", bitmapWidth) - 20f);
        assertEquals(TubeWidgetProvider.etaUnitStartX(bitmapWidth), TubeWidgetProvider.etaIndicatorStartX(bitmapWidth), 0.01f);
    }

    @Test
    public void bitmapAspectRatioMatchesOneLineWidgetBetter() {
        assertTrue(TubeWidgetProvider.bitmapAspectRatio() > 3.9f);
        assertTrue(TubeWidgetProvider.bitmapAspectRatio() < 4.2f);
    }

    @Test
    public void bitmapWidthScalesWithWidgetWidthAndClampsExtremes() {
        assertEquals(1100, TubeWidgetProvider.bitmapWidthForDp(320));
        assertTrue(TubeWidgetProvider.bitmapWidthForDp(500) > TubeWidgetProvider.bitmapWidthForDp(320));
        assertEquals(1100, TubeWidgetProvider.bitmapWidthForDp(120));
        assertEquals(1800, TubeWidgetProvider.bitmapWidthForDp(900));
    }

    private static void assertFits(String routeLabel, String eta) {
        String routeText = TubeWidgetProvider.routeDisplayText(routeLabel, eta);
        assertTrue(
                routeText + " should fit the 5x1 widget display",
                TubeWidgetProvider.displayPixelWidth(routeText) <= MAX_DISPLAY_PIXELS);
    }

    private static Set<String> routeLabels() throws Exception {
        Set<String> labels = new HashSet<>();
        JSONArray stations = index().getJSONArray("stations");
        for (int i = 0; i < stations.length(); i++) {
            JSONArray routes = stations.getJSONObject(i).getJSONArray("routes");
            for (int j = 0; j < routes.length(); j++) {
                JSONObject route = routes.getJSONObject(j);
                labels.add(route.optString("widgetLabel", route.getString("label")));
            }
        }
        return labels;
    }

    private static JSONObject station(String name) throws Exception {
        JSONArray stations = index().getJSONArray("stations");
        for (int i = 0; i < stations.length(); i++) {
            JSONObject station = stations.getJSONObject(i);
            if (name.equals(station.getString("name"))) {
                return station;
            }
        }
        throw new AssertionError("Missing station " + name);
    }

    private static JSONObject index() throws Exception {
        Path path = Paths.get("src/main/assets/tfl_station_index.json");
        if (!Files.exists(path)) {
            path = Paths.get("app/src/main/assets/tfl_station_index.json");
        }
        return new JSONObject(new String(Files.readAllBytes(path)));
    }
}
