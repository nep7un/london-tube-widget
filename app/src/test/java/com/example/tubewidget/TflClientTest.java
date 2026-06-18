package com.example.tubewidget;

import org.junit.Test;

import java.util.Calendar;
import java.util.List;
import java.util.TimeZone;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

public class TflClientTest {
    @Test
    public void parseNextArrivalTextUsesSoonestPrediction() throws Exception {
        String json = "["
                + "{\"timeToStation\":420},"
                + "{\"timeToStation\":130},"
                + "{\"timeToStation\":600}"
                + "]";

        assertEquals("2 mins", TflClient.parseNextArrivalText(json));
    }

    @Test
    public void parseNextArrivalTextShowsSecondsUnderOneMinute() throws Exception {
        String json = "[{\"timeToStation\":8}]";

        assertEquals("8 secs", TflClient.parseNextArrivalText(json));
    }

    @Test
    public void formatEtaTextCanShowClockTimeWithColon() {
        assertEquals("1 sec", TflClient.formatEtaText(1, WidgetSettings.ETA_FORMAT_CLOCK));
        assertEquals("45 secs", TflClient.formatEtaText(45, WidgetSettings.ETA_FORMAT_CLOCK));
        assertEquals("1:38", TflClient.formatEtaText(98, WidgetSettings.ETA_FORMAT_CLOCK));
        assertEquals("10:05", TflClient.formatEtaText(605, WidgetSettings.ETA_FORMAT_CLOCK));
    }

    @Test
    public void formatEtaTextRoundsMinutesWithStandardRulesAfterOneMinute() {
        assertEquals("1 sec", TflClient.formatEtaText(1, WidgetSettings.ETA_FORMAT_ROUNDED));
        assertEquals("45 secs", TflClient.formatEtaText(45, WidgetSettings.ETA_FORMAT_ROUNDED));
        assertEquals("1 min", TflClient.formatEtaText(89, WidgetSettings.ETA_FORMAT_ROUNDED));
        assertEquals("2 mins", TflClient.formatEtaText(90, WidgetSettings.ETA_FORMAT_ROUNDED));
        assertEquals("2 mins", TflClient.formatEtaText(98, WidgetSettings.ETA_FORMAT_ROUNDED));
    }

    @Test
    public void parseScheduledArrivalUsesSoonestJourneyForTodayAndViaStop() throws Exception {
        Calendar now = londonTime(Calendar.MONDAY, 10, 0, 30);

        TflClient.ArrivalResult result = TflClient.parseScheduledArrival(
                timetableJson(),
                "940GZZLUBNK",
                now);

        assertEquals(270, result.seconds);
        assertEquals("5 mins", result.etaText);
    }

    @Test
    public void parseScheduledArrivalIgnoresDifferentViaStopRoutes() throws Exception {
        Calendar now = londonTime(Calendar.MONDAY, 10, 0, 30);

        TflClient.ArrivalResult result = TflClient.parseScheduledArrival(
                timetableJson(),
                "940GZZLUCHX",
                now);

        assertEquals(150, result.seconds);
        assertEquals("3 mins", result.etaText);
    }

    @Test
    public void parseScheduledArrivalReturnsPlaceholderWhenNoTodayJourneyMatches() throws Exception {
        Calendar now = londonTime(Calendar.SATURDAY, 10, 0, 30);

        TflClient.ArrivalResult result = TflClient.parseScheduledArrival(
                timetableJson(),
                "940GZZLUBNK",
                now);

        assertEquals("...", result.etaText);
    }

    @Test
    public void parseNextArrivalTextShowsPlaceholderWhenNoPredictionExists() throws Exception {
        assertEquals("...", TflClient.parseNextArrivalText("[]"));
    }

    @Test
    public void parseNextArrivalTextCanFilterByBranch() throws Exception {
        String json = "["
                + "{\"timeToStation\":60,\"lineId\":\"northern\",\"platformName\":\"Northbound via Bank\"},"
                + "{\"timeToStation\":240,\"lineId\":\"northern\",\"platformName\":\"Northbound via Charing Cross\"}"
                + "]";

        assertEquals("4 mins", TflClient.parseNextArrivalText(json, "charing cross"));
    }

    @Test
    public void parseNextArrivalTextTreatsCxAsCharingCrossBranch() throws Exception {
        String json = "["
                + "{\"timeToStation\":60,\"lineId\":\"northern\",\"platformName\":\"Northbound via Bank\"},"
                + "{\"timeToStation\":180,\"lineId\":\"northern\",\"platformName\":\"Southbound - Platform 4 Morden via CX\",\"towards\":\"Morden via CX\",\"destinationName\":\"Morden Underground Station\"}"
                + "]";

        assertEquals("3 mins", TflClient.parseNextArrivalText(json, "charing cross"));
    }

    @Test
    public void parseNextArrivalTextNormalizesBranchPunctuationAndStationSuffixes() throws Exception {
        String json = "["
                + "{\"timeToStation\":120,\"lineId\":\"district\",\"platformName\":\"Westbound\",\"towards\":\"Kensington (Olympia)\",\"destinationName\":\"Kensington (Olympia) Underground Station\"},"
                + "{\"timeToStation\":300,\"lineId\":\"district\",\"platformName\":\"Westbound\",\"towards\":\"Wimbledon\",\"destinationName\":\"Wimbledon Underground Station\"}"
                + "]";

        assertEquals("2 mins", TflClient.parseNextArrivalText(json, "kensington olympia"));
    }

    @Test
    public void parseNextArrivalTextTreatsCharingXAndCxAsSameBranch() throws Exception {
        String json = "["
                + "{\"timeToStation\":150,\"lineId\":\"northern\",\"platformName\":\"Northbound - Platform 3 Edgware via CX\",\"towards\":\"Edgware via CX\",\"destinationName\":\"Edgware Underground Station\"}"
                + "]";

        assertEquals("3 mins", TflClient.parseNextArrivalText(json, "charing x"));
    }

    @Test
    public void parseNextArrivalTextFiltersByLineAndIgnoresLiveDirection() throws Exception {
        String json = "["
                + "{\"timeToStation\":60,\"lineId\":\"jubilee\",\"direction\":\"outbound\",\"towards\":\"Stratford\",\"destinationName\":\"Stratford Underground Station\"},"
                + "{\"timeToStation\":240,\"lineId\":\"jubilee\",\"direction\":\"inbound\",\"towards\":\"Stanmore\",\"destinationName\":\"Stanmore Underground Station\"}"
                + "]";

        assertEquals("4 mins", TflClient.parseNextArrivalText(json, "jubilee", "stanmore"));
    }

    @Test
    public void parseNextArrivalTextDoesNotUseAnotherLineWithMatchingDestination() throws Exception {
        String json = "["
                + "{\"timeToStation\":60,\"lineId\":\"district\",\"towards\":\"Ealing Broadway\",\"destinationName\":\"Ealing Broadway Underground Station\"},"
                + "{\"timeToStation\":300,\"lineId\":\"central\",\"towards\":\"Ealing Broadway\",\"destinationName\":\"Ealing Broadway Underground Station\"}"
                + "]";

        assertEquals("5 mins", TflClient.parseNextArrivalText(json, "central", "ealing broadway"));
    }

    @Test
    public void parseNextArrivalTextFallsBackToPlatformDirectionForShortTerminatingSimpleRoutes() throws Exception {
        String json = "["
                + "{\"timeToStation\":45,\"lineId\":\"victoria\",\"platformName\":\"Northbound - Platform 2\",\"towards\":\"Brixton\",\"destinationName\":\"Brixton Underground Station\"},"
                + "{\"timeToStation\":120,\"lineId\":\"victoria\",\"platformName\":\"Northbound - Platform 1\",\"towards\":\"Seven Sisters\",\"destinationName\":\"Seven Sisters Underground Station\"}"
                + "]";

        assertEquals("45 secs", TflClient.parseNextArrivalText(json, "victoria", "walthamstow central", "northbound"));
    }

    @Test
    public void parseNextArrivalCarriesEarlyTerminatingDestinationForDisplay() throws Exception {
        String json = "["
                + "{\"timeToStation\":120,\"lineId\":\"victoria\",\"platformName\":\"Northbound - Platform 1\",\"towards\":\"Seven Sisters\",\"destinationName\":\"Seven Sisters Underground Station\"}"
                + "]";

        TflClient.ArrivalResult result = TflClient.parseNextArrival(
                json,
                "victoria",
                "walthamstow central",
                "northbound",
                "Brixton");

        assertEquals("2 mins", result.etaText);
        assertEquals("Seven Sisters", result.destinationLabel);
        assertEquals(true, result.platformFallback);
        assertEquals(false, result.destinationIsStation);
    }

    @Test
    public void parseNextArrivalMarksCurrentStationDestinationAsAmbiguous() throws Exception {
        String json = "["
                + "{\"timeToStation\":45,\"lineId\":\"victoria\",\"platformName\":\"Northbound - Platform 2\",\"towards\":\"Brixton\",\"destinationName\":\"Brixton Underground Station\"}"
                + "]";

        TflClient.ArrivalResult result = TflClient.parseNextArrival(
                json,
                "victoria",
                "walthamstow central",
                "northbound",
                "Brixton");

        assertEquals(true, result.platformFallback);
        assertEquals(true, result.destinationIsStation);
    }

    @Test
    public void parseNextArrivalMatchesShortWorkingFromGeneratedDestinationFilter() throws Exception {
        String json = "["
                + "{\"timeToStation\":90,\"lineId\":\"northern\",\"platformName\":\"Northbound - Platform 3\",\"towards\":\"East Finchley\",\"destinationName\":\"East Finchley Underground Station\"},"
                + "{\"timeToStation\":30,\"lineId\":\"northern\",\"platformName\":\"Northbound - Platform 3\",\"towards\":\"Edgware\",\"destinationName\":\"Edgware Underground Station\"}"
                + "]";

        TflClient.ArrivalResult result = TflClient.parseNextArrival(
                json,
                "northern",
                "high barnet",
                "northbound",
                "kentish town|archway|east finchley|finchley central|high barnet",
                "Tottenham Court Road");

        assertEquals("2 mins", result.etaText);
        assertEquals("East Finchley", result.destinationLabel);
        assertEquals(true, result.platformFallback);
    }

    @Test
    public void parseNextArrivalDoesNotMatchDifferentBranchOutsideDestinationFilter() throws Exception {
        String json = "["
                + "{\"timeToStation\":30,\"lineId\":\"northern\",\"platformName\":\"Northbound - Platform 3\",\"towards\":\"Edgware\",\"destinationName\":\"Edgware Underground Station\"}"
                + "]";

        TflClient.ArrivalResult result = TflClient.parseNextArrival(
                json,
                "northern",
                "high barnet",
                "northbound",
                "high barnet|kentish town|archway|east finchley|finchley central",
                "Tottenham Court Road");

        assertEquals("...", result.etaText);
    }

    @Test
    public void parseNextArrivalStopAtDestinationAcceptsAnyTrainThatContinuesThere() throws Exception {
        String json = "["
                + "{\"timeToStation\":30,\"lineId\":\"northern\",\"platformName\":\"Northbound - Platform 3\",\"towards\":\"Edgware\",\"destinationName\":\"Edgware Underground Station\"},"
                + "{\"timeToStation\":90,\"lineId\":\"northern\",\"platformName\":\"Northbound - Platform 3\",\"towards\":\"Mill Hill East\",\"destinationName\":\"Mill Hill East Underground Station\"},"
                + "{\"timeToStation\":120,\"lineId\":\"northern\",\"platformName\":\"Northbound - Platform 3\",\"towards\":\"High Barnet\",\"destinationName\":\"High Barnet Underground Station\"}"
                + "]";

        TflClient.ArrivalResult result = TflClient.parseNextArrival(
                json,
                "northern",
                "",
                "",
                "archway|highgate|east finchley|finchley central|mill hill east|high barnet",
                "Tottenham Court Road");

        assertEquals("2 mins", result.etaText);
        assertEquals("Mill Hill East", result.destinationLabel);
    }

    @Test
    public void parseNextArrivalDirectionOptionAcceptsMultipleBranches() throws Exception {
        String json = "["
                + "{\"timeToStation\":90,\"lineId\":\"northern\",\"platformName\":\"Northbound - Platform 3\",\"towards\":\"High Barnet\",\"destinationName\":\"High Barnet Underground Station\"},"
                + "{\"timeToStation\":120,\"lineId\":\"northern\",\"platformName\":\"Northbound - Platform 3\",\"towards\":\"Edgware\",\"destinationName\":\"Edgware Underground Station\"}"
                + "]";

        TflClient.ArrivalResult result = TflClient.parseNextArrival(
                json,
                "northern",
                "",
                "northbound",
                "edgware|high barnet|mill hill east",
                "Tottenham Court Road");

        assertEquals("2 mins", result.etaText);
        assertEquals("High Barnet", result.destinationLabel);
    }

    @Test
    public void parseNextArrivalDirectionOptionRejectsOppositePlatformEvenWhenDestinationMatches() throws Exception {
        String json = "["
                + "{\"timeToStation\":60,\"lineId\":\"northern\",\"platformName\":\"Northbound - Platform 1\",\"towards\":\"High Barnet via Bank\",\"destinationName\":\"High Barnet Underground Station\"},"
                + "{\"timeToStation\":180,\"lineId\":\"northern\",\"platformName\":\"Southbound - Platform 2\",\"towards\":\"Morden via Bank\",\"destinationName\":\"Morden Underground Station\"}"
                + "]";

        TflClient.ArrivalResult result = TflClient.parseNextArrival(
                json,
                "northern",
                "",
                "southbound",
                "high barnet|morden",
                "Totteridge & Whetstone");

        assertEquals("3 mins", result.etaText);
        assertEquals("Morden", result.destinationLabel);
        assertEquals("Northern Morden via Bank", result.liveAdvertisedLabel);
    }

    @Test
    public void parseNextArrivalDoesNotMatchViaTextAsDestination() throws Exception {
        String json = "["
                + "{\"timeToStation\":60,\"lineId\":\"northern\",\"platformName\":\"Northbound - Platform 1\",\"towards\":\"High Barnet via Bank\",\"destinationName\":\"High Barnet Underground Station\"},"
                + "{\"timeToStation\":180,\"lineId\":\"northern\",\"platformName\":\"Southbound - Platform 2\",\"towards\":\"Morden via Bank\",\"destinationName\":\"Morden Underground Station\"}"
                + "]";

        TflClient.ArrivalResult result = TflClient.parseNextArrival(
                json,
                "northern",
                "",
                "",
                "bank|morden",
                "Totteridge & Whetstone");

        assertEquals("3 mins", result.etaText);
        assertEquals("Morden", result.destinationLabel);
        assertEquals("Northern Morden via Bank", result.liveAdvertisedLabel);
    }

    @Test
    public void parseNextArrivalBranchOptionRejectsTrainThatCameFromBranchButGoesElsewhere() throws Exception {
        String json = "["
                + "{\"timeToStation\":60,\"lineId\":\"northern\",\"platformName\":\"Northbound - Platform 1\",\"towards\":\"High Barnet via Bank\",\"destinationName\":\"High Barnet Underground Station\"},"
                + "{\"timeToStation\":180,\"lineId\":\"northern\",\"platformName\":\"Southbound - Platform 2\",\"towards\":\"Morden via Bank\",\"destinationName\":\"Morden Underground Station\"}"
                + "]";

        TflClient.ArrivalResult result = TflClient.parseNextArrival(
                json,
                "northern",
                "bank",
                "",
                "woodside park|west finchley|finchley central|east finchley|highgate|archway|tufnell park|kentish town|camden town|king's cross st. pancras|angel|old street|moorgate|bank|london bridge|borough|elephant & castle|morden",
                "Totteridge & Whetstone");

        assertEquals("3 mins", result.etaText);
        assertEquals("Morden", result.destinationLabel);
        assertEquals("Northern Morden via Bank", result.liveAdvertisedLabel);
    }

    @Test
    public void parseNextArrivalGenericBranchWithDifferentTerminiUsesDownstreamDestination() throws Exception {
        String json = "["
                + "{\"timeToStation\":60,\"lineId\":\"example\",\"lineName\":\"Example\",\"platformName\":\"Platform 1\",\"towards\":\"North Terminal via River\",\"destinationName\":\"North Terminal Station\"},"
                + "{\"timeToStation\":180,\"lineId\":\"example\",\"lineName\":\"Example\",\"platformName\":\"Platform 2\",\"towards\":\"South Terminal via Hill\",\"destinationName\":\"South Terminal Station\"}"
                + "]";

        TflClient.ArrivalResult result = TflClient.parseNextArrival(
                json,
                "example",
                "hill",
                "",
                "hill junction|south terminal",
                "Central Interchange");

        assertEquals("3 mins", result.etaText);
        assertEquals("South Terminal", result.destinationLabel);
        assertEquals("Example South Terminal via Hill", result.liveAdvertisedLabel);
    }

    @Test
    public void parseNextArrivalGenericBranchWithSharedTerminusRequiresBranchMarker() throws Exception {
        String json = "["
                + "{\"timeToStation\":60,\"lineId\":\"example\",\"lineName\":\"Example\",\"platformName\":\"Platform 1\",\"towards\":\"Airport via River\",\"destinationName\":\"Airport Station\"},"
                + "{\"timeToStation\":180,\"lineId\":\"example\",\"lineName\":\"Example\",\"platformName\":\"Platform 2\",\"towards\":\"Airport via Hill\",\"destinationName\":\"Airport Station\"}"
                + "]";

        TflClient.ArrivalResult result = TflClient.parseNextArrival(
                json,
                "example",
                "hill",
                "",
                "hill junction|airport",
                "Central Interchange");

        assertEquals("3 mins", result.etaText);
        assertEquals("Airport", result.destinationLabel);
        assertEquals("Example Airport via Hill", result.liveAdvertisedLabel);
    }

    @Test
    public void parseNextArrivalGenericTerminusBranchCanMatchWithoutViaMarker() throws Exception {
        String json = "["
                + "{\"timeToStation\":60,\"lineId\":\"example\",\"lineName\":\"Example\",\"platformName\":\"Platform 1\",\"towards\":\"North Terminal\",\"destinationName\":\"North Terminal Station\"},"
                + "{\"timeToStation\":180,\"lineId\":\"example\",\"lineName\":\"Example\",\"platformName\":\"Platform 2\",\"towards\":\"South Terminal\",\"destinationName\":\"South Terminal Station\"}"
                + "]";

        TflClient.ArrivalResult result = TflClient.parseNextArrival(
                json,
                "example",
                "south terminal",
                "",
                "hill junction|south terminal",
                "Central Interchange");

        assertEquals("3 mins", result.etaText);
        assertEquals("South Terminal", result.destinationLabel);
        assertEquals("Example South Terminal", result.liveAdvertisedLabel);
    }

    @Test
    public void parseNextArrivalGenericMixedTopologyRejectsOtherBranchTerminus() throws Exception {
        String json = "["
                + "{\"timeToStation\":60,\"lineId\":\"example\",\"lineName\":\"Example\",\"platformName\":\"Platform 1\",\"towards\":\"Harbour Terminal\",\"destinationName\":\"Harbour Terminal Station\"},"
                + "{\"timeToStation\":120,\"lineId\":\"example\",\"lineName\":\"Example\",\"platformName\":\"Platform 2\",\"towards\":\"Airport via Hill\",\"destinationName\":\"Airport Station\"},"
                + "{\"timeToStation\":180,\"lineId\":\"example\",\"lineName\":\"Example\",\"platformName\":\"Platform 2\",\"towards\":\"Outer Park via Hill\",\"destinationName\":\"Outer Park Station\"}"
                + "]";

        TflClient.ArrivalResult result = TflClient.parseNextArrival(
                json,
                "example",
                "hill",
                "",
                "hill junction|shared market|airport|outer park",
                "Central Interchange");

        assertEquals("2 mins", result.etaText);
        assertEquals("Airport", result.destinationLabel);
        assertEquals("Example Airport via Hill", result.liveAdvertisedLabel);
    }

    @Test
    public void parseNextArrivalDoesNotTreatEmbankmentAsBankBranch() throws Exception {
        String json = "["
                + "{\"timeToStation\":90,\"lineId\":\"northern\",\"platformName\":\"Southbound - Platform 4\",\"towards\":\"Morden via CX\",\"destinationName\":\"Morden Underground Station\"}"
                + "]";

        assertEquals("...", TflClient.parseNextArrivalText(json, "northern", "bank", "southbound"));
    }

    @Test
    public void parseNextArrivalKeepsViaBranchMarkerWhenUsingDestinationFilter() throws Exception {
        String json = "["
                + "{\"timeToStation\":60,\"lineId\":\"northern\",\"platformName\":\"Southbound via Bank\",\"towards\":\"Morden via Bank\",\"destinationName\":\"Morden Underground Station\"},"
                + "{\"timeToStation\":120,\"lineId\":\"northern\",\"platformName\":\"Southbound via Charing Cross\",\"towards\":\"Kennington via CX\",\"destinationName\":\"Kennington Underground Station\"}"
                + "]";

        TflClient.ArrivalResult result = TflClient.parseNextArrival(
                json,
                "northern",
                "charing cross",
                "southbound",
                "charing cross|kennington|morden",
                "Totteridge & Whetstone");

        assertEquals("2 mins", result.etaText);
        assertEquals("Kennington", result.destinationLabel);
    }

    @Test
    public void parseNextArrivalMatchesCharingCrossBranchToBatterseaWhenAdvertisedViaCx() throws Exception {
        String json = "["
                + "{\"timeToStation\":90,\"lineId\":\"northern\",\"lineName\":\"Northern\",\"platformName\":\"Southbound - Platform 2\",\"towards\":\"Battersea via CX\",\"destinationName\":\"Battersea Power Station Underground Station\"}"
                + "]";

        TflClient.ArrivalResult result = TflClient.parseNextArrival(
                json,
                "northern",
                "charing cross|charing x|cx",
                "",
                "woodside park|west finchley|finchley central|east finchley|highgate|archway|tufnell park|kentish town|camden town|mornington crescent|euston|warren street|goodge street|tottenham court road|leicester square|charing cross|embankment|waterloo|kennington|nine elms|battersea power station|oval|stockwell|clapham north|clapham common|clapham south|balham|tooting bec|tooting broadway|colliers wood|south wimbledon|morden",
                "Totteridge & Whetstone");

        assertEquals("2 mins", result.etaText);
        assertEquals("Battersea Power Station", result.destinationLabel);
        assertEquals("Northern Battersea via CX", result.liveAdvertisedLabel);
    }

    @Test
    public void parseNextArrivalDoesNotInferStrictBranchFromDestinationWithoutViaMarker() throws Exception {
        String json = "["
                + "{\"timeToStation\":90,\"lineId\":\"northern\",\"platformName\":\"Southbound - Platform 1\",\"towards\":\"Battersea Power Station\",\"destinationName\":\"Battersea Power Station Underground Station\"}"
                + "]";

        TflClient.ArrivalResult result = TflClient.parseNextArrival(
                json,
                "northern",
                "charing cross",
                "southbound",
                "tottenham court road|charing cross|nine elms|battersea power station",
                "Totteridge & Whetstone");

        assertEquals("...", result.etaText);
    }

    @Test
    public void parseNextArrivalCarriesLiveAdvertisedTextFromTowards() throws Exception {
        String json = "["
                + "{\"timeToStation\":90,\"lineId\":\"northern\",\"lineName\":\"Northern\",\"platformName\":\"Southbound - Platform 2\",\"towards\":\"Battersea via CX\",\"destinationName\":\"Battersea Power Station Underground Station\"}"
                + "]";

        TflClient.ArrivalResult result = TflClient.parseNextArrival(
                json,
                "northern",
                "",
                "",
                "tottenham court road|charing cross|nine elms|battersea power station",
                "Totteridge & Whetstone");

        assertEquals("2 mins", result.etaText);
        assertEquals("Battersea Power Station", result.destinationLabel);
        assertEquals("Northern Battersea via CX", result.liveAdvertisedLabel);
    }

    @Test
    public void parseNextArrivalCarriesGenericLiveAdvertisedTextFromTowards() throws Exception {
        String json = "["
                + "{\"timeToStation\":90,\"lineId\":\"central\",\"lineName\":\"Central\",\"platformName\":\"Eastbound - Platform 2\",\"towards\":\"Hainault via Newbury Park\",\"destinationName\":\"Hainault Underground Station\"}"
                + "]";

        TflClient.ArrivalResult result = TflClient.parseNextArrival(
                json,
                "central",
                "",
                "",
                "hainault|newbury park",
                "Tottenham Court Road");

        assertEquals("2 mins", result.etaText);
        assertEquals("Central Hainault via Newbury Park", result.liveAdvertisedLabel);
    }

    @Test
    public void parseNextArrivalFallsBackToDestinationNameWhenTowardsIsBlank() throws Exception {
        String json = "["
                + "{\"timeToStation\":90,\"lineId\":\"dlr\",\"lineName\":\"DLR\",\"platformName\":\"Platform 3\",\"towards\":\"\",\"destinationName\":\"Beckton DLR Station\"}"
                + "]";

        TflClient.ArrivalResult result = TflClient.parseNextArrival(
                json,
                "dlr",
                "",
                "",
                "beckton",
                "Canning Town");

        assertEquals("2 mins", result.etaText);
        assertEquals("DLR Beckton", result.liveAdvertisedLabel);
    }

    @Test
    public void parseNextArrivalTextDoesNotUsePlatformFallbackForStrictNorthernBranches() throws Exception {
        String json = "["
                + "{\"timeToStation\":90,\"lineId\":\"northern\",\"platformName\":\"Northbound via Bank\",\"towards\":\"High Barnet via Bank\",\"destinationName\":\"High Barnet Underground Station\"}"
                + "]";

        assertEquals("...", TflClient.parseNextArrivalText(json, "northern", "charing cross", "northbound"));
    }

    @Test
    public void parseNextArrivalTextDoesNotUsePlatformFallbackForDifferentNorthernTerminusBranch() throws Exception {
        String json = "["
                + "{\"timeToStation\":90,\"lineId\":\"northern\",\"platformName\":\"Northbound - Platform 3\",\"towards\":\"Edgware\",\"destinationName\":\"Edgware Underground Station\"}"
                + "]";

        assertEquals("...", TflClient.parseNextArrivalText(json, "northern", "high barnet", "northbound"));
    }

    @Test
    public void parseFirstStopPointIdUsesFirstSearchMatch() throws Exception {
        String json = "{"
                + "\"matches\":["
                + "{\"id\":\"940GZZLUBXN\",\"name\":\"Brixton Underground Station\"},"
                + "{\"id\":\"940GZZLUVXL\",\"name\":\"Vauxhall Underground Station\"}"
                + "]"
                + "}";

        assertEquals("940GZZLUBXN", TflClient.parseFirstStopPointId(json, "Brixton"));
    }

    @Test
    public void parseStationSuggestionsUsesSearchMatches() throws Exception {
        String json = "{"
                + "\"matches\":["
                + "{\"id\":\"940GZZLUBXN\",\"name\":\"Brixton Underground Station\"},"
                + "{\"id\":\"940GZZLUVXL\",\"name\":\"Vauxhall Underground Station\"}"
                + "]"
                + "}";

        List<StationSuggestion> suggestions = TflClient.parseStationSuggestions(json);

        assertEquals(2, suggestions.size());
        assertEquals("940GZZLUBXN", suggestions.get(0).id);
        assertEquals("Brixton Underground Station", suggestions.get(0).name);
    }

    @Test
    public void parseRouteOptionsUsesGenericPlatformDirections() throws Exception {
        String json = "["
                + "{\"direction\":\"inbound\",\"lineId\":\"northern\",\"lineName\":\"Northern\",\"platformName\":\"Northbound via Charing Cross\",\"timeToStation\":120},"
                + "{\"direction\":\"inbound\",\"lineId\":\"northern\",\"lineName\":\"Northern\",\"platformName\":\"Northbound via Bank\",\"timeToStation\":180},"
                + "{\"direction\":\"inbound\",\"lineId\":\"bakerloo\",\"lineName\":\"Bakerloo\",\"platformName\":\"Northbound\",\"timeToStation\":240},"
                + "{\"direction\":\"outbound\",\"lineId\":\"jubilee\",\"lineName\":\"Jubilee\",\"platformName\":\"Southbound\",\"timeToStation\":300}"
                + "]";

        List<RouteOption> options = TflClient.parseRouteOptions(json);

        assertEquals(3, options.size());
        assertRoute(options, "Bakerloo Northbound", "inbound", "");
        assertRoute(options, "Jubilee Southbound", "outbound", "");
        assertRoute(options, "Northern Northbound", "inbound", "");
    }

    @Test
    public void parseRouteOptionsDoesNotInventLineSpecificBranches() throws Exception {
        String json = "["
                + "{\"direction\":\"outbound\",\"lineId\":\"northern\",\"lineName\":\"Northern\",\"platformName\":\"Northbound\",\"towards\":\"High Barnet\",\"destinationName\":\"High Barnet Underground Station\",\"timeToStation\":120},"
                + "{\"direction\":\"inbound\",\"lineId\":\"northern\",\"lineName\":\"Northern\",\"platformName\":\"Southbound\",\"towards\":\"Morden\",\"destinationName\":\"Morden Underground Station\",\"timeToStation\":180}"
                + "]";

        List<RouteOption> options = TflClient.parseRouteOptions(json, "940GZZLUTAW");

        assertEquals(2, options.size());
        assertRoute(options, "Northern Northbound", "outbound", "");
        assertRoute(options, "Northern Southbound", "inbound", "");
    }

    @Test
    public void parseRouteOptionsFallsBackToStopPointLinesWhenArrivalsAreEmpty() throws Exception {
        String stopPointJson = "{"
                + "\"lines\":["
                + "{\"id\":\"central\",\"name\":\"Central\",\"modeName\":\"tube\"},"
                + "{\"id\":\"northern\",\"name\":\"Northern\",\"modeName\":\"tube\"},"
                + "{\"id\":\"elizabeth\",\"name\":\"Elizabeth\",\"modeName\":\"elizabeth-line\"}"
                + "]"
                + "}";

        List<RouteOption> options = TflClient.parseRouteOptions("[]", "940GZZLUTCR", stopPointJson);

        assertEquals(2, options.size());
        assertRoute(options, "Central", "inbound", "");
        assertRoute(options, "Northern", "inbound", "");
    }

    private static Calendar londonTime(int dayOfWeek, int hour, int minute, int second) {
        Calendar calendar = Calendar.getInstance(TimeZone.getTimeZone("Europe/London"));
        calendar.clear();
        calendar.set(2026, Calendar.JUNE, 15, hour, minute, second);
        while (calendar.get(Calendar.DAY_OF_WEEK) != dayOfWeek) {
            calendar.add(Calendar.DAY_OF_MONTH, 1);
        }
        return calendar;
    }

    private static String timetableJson() {
        return "{"
                + "\"timetable\":{"
                + "\"routes\":[{"
                + "\"stationIntervals\":["
                + "{\"id\":0,\"intervals\":[{\"stopId\":\"940GZZLUBNK\"}]},"
                + "{\"id\":1,\"intervals\":[{\"stopId\":\"940GZZLUCHX\"}]}"
                + "],"
                + "\"schedules\":[{"
                + "\"name\":\"Monday - Friday\","
                + "\"knownJourneys\":["
                + "{\"hour\":10,\"minute\":5,\"intervalId\":0},"
                + "{\"hour\":10,\"minute\":3,\"intervalId\":1},"
                + "{\"hour\":10,\"minute\":12,\"intervalId\":0}"
                + "]"
                + "}]"
                + "}]"
                + "}"
                + "}";
    }

    private static void assertRoute(List<RouteOption> options, String label, String direction, String branchFilter) {
        RouteOption route = null;
        for (RouteOption option : options) {
            if (option.label.equals(label)) {
                route = option;
                break;
            }
        }

        assertNotNull("Expected route " + label, route);
        assertEquals(direction, route.direction);
        assertEquals(branchFilter, route.branchFilter);
    }
}
