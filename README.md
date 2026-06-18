# Tube Widget

A tiny Android home-screen widget for showing the next London Underground arrival from a configured station.

## Current MVP

- Small widget tile shows the next ETA in an amber seven-segment station-display style, for example `2 MIN`.
- Tap the widget to refresh immediately.
- App settings let you set:
  - Station name with local autocomplete suggestions
  - Route/line from a local dropdown
- Defaults are set to Brixton / Victoria / inbound.

## Open In Android Studio

1. Open Android Studio.
2. Choose **Open**.
3. Select `C:\Users\lzsom\Projects\tube-widget`.
4. Let Gradle sync.
5. Run the app on your phone.
6. Add **Tube Widget** to the home screen.

## Local API Key

You can put your TfL key in `local.properties` so the app uses it by default:

```properties
tfl.apiKey=your-key-here
```

`local.properties` is ignored by Git, but the key is still embedded in your local APK when you build it.

## Notes

This first version uses one global setting for all widget instances. The next useful step is per-widget configuration, so different home-screen widgets can show different stations.

See `docs/TFL_API_REVIEW.md` for the TfL endpoint choices and alternatives reviewed.

## Refresh Static Station Data

Regenerate the bundled station index from TfL's detailed station data:

```powershell
$zip = "$env:TEMP\tfl-stationdata-detailed.zip"
Invoke-WebRequest -Uri "https://api.tfl.gov.uk/stationdata/tfl-stationdata-detailed.zip" -OutFile $zip
python tools\generate_station_index.py $zip app\src\main\assets\tfl_station_index.json
```

The generator writes station display shortnames into the static JSON as `stationCode`; the Android app reads that field directly rather than generating abbreviations at runtime.

## Tests

Unit tests cover TfL arrival parsing and station-search parsing:

```powershell
.\gradlew test
```

There is also an opt-in live TfL integration test. It is skipped unless enabled:

```powershell
$env:RUN_TFL_INTEGRATION="true"
$env:TFL_API_KEY="your-key-if-needed"
.\gradlew test
```
