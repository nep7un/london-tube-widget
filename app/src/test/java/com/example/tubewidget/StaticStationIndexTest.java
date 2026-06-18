package com.example.tubewidget;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

public class StaticStationIndexTest {
    @Test
    public void tottenhamCourtRoadIncludesSplitTubeAndElizabethOptions() throws Exception {
        JSONObject station = station("Tottenham Court Road");

        assertRoute(station, "Central · Line/branch to Ealing Broadway");
        assertRoute(station, "Central · Line/branch to Epping");
        assertRoute(station, "Central · Line/branch to West Ruislip");
        assertRoute(station, "Northern · Line/branch to Edgware");
        assertRoute(station, "Northern · Line/branch to High Barnet");
        assertRoute(station, "Northern · Line/branch to Mill Hill East");
        assertRoute(station, "Northern · Line/branch to Battersea Power Station");
        assertRoute(station, "Northern · Line/branch to Morden");
        assertRoute(station, "Northern · Stop at Archway");
        assertRoute(station, "Northern · Northbound");
        assertRoute(station, "Northern · Southbound");
        assertRoute(station, "Elizabeth · Line/branch to Abbey Wood");
        assertRoute(station, "Elizabeth · Line/branch to Heathrow Terminal 4");
        assertRoute(station, "Elizabeth · Line/branch to Heathrow Terminal 5");
        assertRoute(station, "Elizabeth · Line/branch to Reading");
        assertRoute(station, "Elizabeth · Line/branch to Shenfield");

        assertNoRoute(station, "Northern to Edgware / High Barnet");
        assertNoRoute(station, "Northern via Charing X to Morden");
    }

    @Test
    public void totteridgeIncludesEnrichedNorthernBranches() throws Exception {
        JSONObject station = station("Totteridge & Whetstone");

        assertRoute(station, "Northern · Line/branch to High Barnet");
        assertRoute(station, "Northern · Line/branch via Bank");
        assertRoute(station, "Northern · Line/branch via Charing X");
        assertRoute(station, "Northern · Southbound");
        assertNoDestination(findRoute(station, "Northern · Southbound"), "high barnet");
        assertNoRoute(station, "Northern · Line/branch to Morden");
    }

    @Test
    public void routeSequenceTerminiFillMissingNorthernBranchOptions() throws Exception {
        assertRoute(station("Finchley Central"), "Northern · Line/branch to Mill Hill East");
        assertRoute(station("East Finchley"), "Northern · Line/branch to Mill Hill East");
        assertRoute(station("Camden Town"), "Northern · Line/branch to Mill Hill East");
    }

    @Test
    public void generatedDestinationFiltersSeparateNorthernBranches() throws Exception {
        JSONObject tottenhamCourtRoad = station("Tottenham Court Road");
        JSONObject highBarnet = findRoute(tottenhamCourtRoad, "Northern · Line/branch to High Barnet");
        JSONObject edgware = findRoute(tottenhamCourtRoad, "Northern · Line/branch to Edgware");

        assertDestination(highBarnet, "east finchley");
        assertDestination(highBarnet, "high barnet");
        assertNoDestination(highBarnet, "edgware");

        assertDestination(edgware, "golders green");
        assertDestination(edgware, "edgware");
        assertNoDestination(edgware, "high barnet");
    }

    @Test
    public void generatedDestinationFiltersSeparateNorthernViaBranches() throws Exception {
        JSONObject station = station("Totteridge & Whetstone");
        JSONObject viaBank = findRoute(station, "Northern · Line/branch via Bank");
        JSONObject viaCharingX = findRoute(station, "Northern · Line/branch via Charing X");

        assertDestination(viaBank, "bank");
        assertDestination(viaBank, "london bridge");
        assertNoDestination(viaBank, "charing cross");
        assertNoDestination(viaBank, "embankment");

        assertDestination(viaCharingX, "charing cross");
        assertDestination(viaCharingX, "embankment");
        assertDestination(viaCharingX, "nine elms");
        assertDestination(viaCharingX, "battersea power station");
        assertNoDestination(viaCharingX, "bank");
    }

    @Test
    public void generatedDestinationFiltersIncludeSimpleLineShortWorkings() throws Exception {
        JSONObject route = findRoute(station("Brixton"), "Victoria · Line/branch to Walthamstow Central");

        assertDestination(route, "seven sisters");
        assertDestination(route, "walthamstow central");
    }

    @Test
    public void brixtonIncludesVictoriaRoute() throws Exception {
        assertRoute(station("Brixton"), "Victoria · Line/branch to Walthamstow Central");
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

    private static void assertRoute(JSONObject station, String label) throws Exception {
        assertNotNull("Expected route " + label, findRoute(station, label));
    }

    private static void assertDestination(JSONObject route, String destination) throws Exception {
        assertTrue("Expected destination " + destination + " in " + route.getString("label"),
                hasDestination(route, destination));
    }

    private static void assertNoDestination(JSONObject route, String destination) throws Exception {
        assertFalse("Unexpected destination " + destination + " in " + route.getString("label"),
                hasDestination(route, destination));
    }

    private static boolean hasDestination(JSONObject route, String destination) {
        JSONArray destinations = route.optJSONArray("destinationFilter");
        if (destinations == null && route.has("destinationFilterRef")) {
            destinations = indexDestinationFilters().optJSONArray(route.optInt("destinationFilterRef", -1));
        }
        if (destinations == null) {
            return false;
        }
        for (int i = 0; i < destinations.length(); i++) {
            if (destination.equals(destinations.optString(i))) {
                return true;
            }
        }
        return false;
    }

    private static JSONArray indexDestinationFilters() {
        try {
            return index().optJSONArray("destinationFilters");
        } catch (Exception exception) {
            return null;
        }
    }

    private static void assertNoRoute(JSONObject station, String label) throws Exception {
        assertFalse("Unexpected route " + label, findRoute(station, label) != null);
    }

    private static JSONObject findRoute(JSONObject station, String label) throws Exception {
        JSONArray routes = station.getJSONArray("routes");
        for (int i = 0; i < routes.length(); i++) {
            JSONObject route = routes.getJSONObject(i);
            if (label.equals(route.getString("label"))) {
                return route;
            }
        }
        return null;
    }
}
