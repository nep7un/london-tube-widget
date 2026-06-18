# TfL API Review

The app now follows a static-first model:

- Settings UI uses bundled static station data.
- Live TfL is used only for next-arrival ETA refreshes.

The TfL portal labels the old single "Unified API" document as legacy documentation, but the grouped APIs still use `https://api.tfl.gov.uk/...` paths. Runtime calls in this app should be understood as grouped **Line** API calls.

## Static Settings Data

Settings data is generated offline from:

```text
https://api.tfl.gov.uk/stationdata/tfl-stationdata-detailed.zip
```

The generator reads:

```text
Stations.csv
Platforms.csv
PlatformServices.csv
ModesAndLines.csv
```

and writes:

```text
app/src/main/assets/tfl_station_index.json
```

This bundled asset powers:

- station autocomplete
- station StopPoint lookup
- line/mode choices
- route/destination choices
- widget station shortnames via the precomputed `stationCode` field

Included modes/lines:

- Tube
- Elizabeth line
- DLR
- London Overground line names
- Tram

National Rail is intentionally excluded for now.

## Live ETA Endpoint

The widget refresh path uses the smaller line-scoped arrivals endpoint:

```text
GET /Line/{lineId}/Arrivals/{stopPointId}?direction={inbound|outbound}
```

The response contains the fields needed for local filtering:

```text
lineId
direction
platformName
towards
destinationName
timeToStation
modeName
```

The app filters the response locally with the selected static route tokens, for example `morden`, `high barnet`, `bank`, `charing x`, `abbey wood`, or `reading`.

## Reviewed Alternatives

- `GET /StopPoint/{stopPointId}/Arrivals`
  - Useful for multi-line dashboards, but larger than needed for one saved route.

- `GET /StopPoint/Search/{query}`
  - No longer needed in settings because station autocomplete is local.

- `GET /StopPoint/{id}`
  - No longer needed in settings because served lines/routes come from the generated asset.

- `GET /Line/{id}/Route/Sequence/{direction}` and `GET /StopPoint/{id}/Route`
  - Potential future inputs to improve the generator's branch atlas, but not runtime dependencies.

- Journey, Trackernet, Station Data runtime APIs, Status, Crowding, Mode, Search, Place, Vehicle, Road
  - Not needed for this widget's core ETA flow.
