import csv
import json
import re
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
import zipfile
from collections import defaultdict
from datetime import datetime, timezone
from pathlib import Path


INCLUDED_LINES = {
    "bakerloo": ("tube", "Bakerloo"),
    "central": ("tube", "Central"),
    "circle": ("tube", "Circle"),
    "district": ("tube", "District"),
    "hammersmith-city": ("tube", "Hammersmith & City"),
    "jubilee": ("tube", "Jubilee"),
    "metropolitan": ("tube", "Metropolitan"),
    "northern": ("tube", "Northern"),
    "piccadilly": ("tube", "Piccadilly"),
    "victoria": ("tube", "Victoria"),
    "waterloo-city": ("tube", "Waterloo & City"),
    "elizabeth": ("elizabeth", "Elizabeth"),
    "dlr": ("dlr", "DLR"),
    "tram": ("tram", "Tram"),
    "liberty": ("overground", "Liberty"),
    "lioness": ("overground", "Lioness"),
    "mildmay": ("overground", "Mildmay"),
    "suffragette": ("overground", "Suffragette"),
    "weaver": ("overground", "Weaver"),
    "windrush": ("overground", "Windrush"),
}

SOURCE_URL = "https://api.tfl.gov.uk/stationdata/tfl-stationdata-detailed.zip"

EXPLICIT_ROUTE_OPTIONS = {
    "910GTOTCTRD": [
        {
            "label": "Elizabeth to Abbey Wood",
            "stopPointId": "910GTOTCTRD",
            "lineId": "elizabeth",
            "mode": "elizabeth",
            "direction": "inbound",
            "matchTokens": ["abbey wood"],
            "platformDirections": ["Eastbound"],
        },
        {
            "label": "Elizabeth to Shenfield",
            "stopPointId": "910GTOTCTRD",
            "lineId": "elizabeth",
            "mode": "elizabeth",
            "direction": "inbound",
            "matchTokens": ["shenfield"],
            "platformDirections": ["Eastbound"],
        },
        {
            "label": "Elizabeth to Heathrow",
            "stopPointId": "910GTOTCTRD",
            "lineId": "elizabeth",
            "mode": "elizabeth",
            "direction": "outbound",
            "matchTokens": ["heathrow"],
            "platformDirections": ["Westbound"],
        },
        {
            "label": "Elizabeth to Reading",
            "stopPointId": "910GTOTCTRD",
            "lineId": "elizabeth",
            "mode": "elizabeth",
            "direction": "outbound",
            "matchTokens": ["reading"],
            "platformDirections": ["Westbound"],
        },
    ],
    "940GZZLUTAW": [
        {
            "label": "Northern to High Barnet",
            "stopPointId": "940GZZLUTAW",
            "lineId": "northern",
            "mode": "tube",
            "direction": "outbound",
            "matchTokens": ["high barnet"],
            "platformDirections": ["Northbound"],
        },
        {
            "label": "Northern via Bank",
            "stopPointId": "940GZZLUTAW",
            "lineId": "northern",
            "mode": "tube",
            "direction": "inbound",
            "matchTokens": ["bank"],
            "platformDirections": ["Southbound"],
        },
        {
            "label": "Northern via Charing X",
            "stopPointId": "940GZZLUTAW",
            "lineId": "northern",
            "mode": "tube",
            "direction": "inbound",
            "matchTokens": ["charing cross", "charing x", " cx"],
            "platformDirections": ["Southbound"],
        },
    ],
}

AMBIGUOUS_STATION_CODES = {
    "baker street": "BAST",
    "barking": "BARG",
    "barkingside": "BARE",
    "blackfriars": "BLAS",
    "blackwall": "BLAL",
    "bond street": "BOST",
    "camden town": "CAMT",
    "canada water": "CAWA",
    "canary wharf": "CAWH",
    "canning town": "CANT",
    "carpenders park": "CAPA",
    "chesham": "CHEM",
    "cheshunt": "CHET",
    "crystal palace": "CRPA",
    "dagenham heathway": "DAHE",
    "denmark hill": "DEHI",
    "ealing common": "EACO",
    "edgware road": "EDRO",
    "elephant & castle": "ELCA",
    "elm park": "ELPA",
    "elverson road": "ELRO",
    "emerson park": "EMPA",
    "gidea park": "GIPA",
    "green park": "GRPA",
    "greenford": "GRED",
    "greenwich": "GREH",
    "hackney central": "HACE",
    "hackney wick": "HAWI",
    "harold wood": "HAWO",
    "harrow & wealdstone": "HAWE",
    "hatch end": "HAEN",
    "hendon central": "HECE",
    "hounslow east": "HOEA",
    "hounslow west": "HOWE",
    "newbury park": "NEPA",
    "northwick park": "NOPA",
    "roding valley": "ROVA",
    "royal victoria": "ROVI",
    "seven kings": "SEKI",
    "shoreditch high street": "SHHIST",
    "south kensington": "SOKE",
    "south tottenham": "SOTO",
    "southfields": "SOUS",
    "southwark": "SOUK",
    "stratford high street": "STHIST",
    "sudbury town": "SUTO",
    "tottenham hale": "TOHA",
    "tower hill": "TOHI",
    "walthamstow central": "WACE",
    "watford junction": "WAJU",
    "wembley central": "WECE",
    "wembley park": "WEPA",
    "west croydon": "WECR",
    "west ham": "WEHAM",
    "west hampstead": "WEHAMP",
    "westferry": "WESY",
    "westminster": "WESR",
    "willesden junction": "WIJU",
    "woodside park": "WOPA",
}


def normalize(value):
    return re.sub(r"\s+", " ", value.strip().lower().replace("&amp;", "&"))


def compact_station_name(station_name):
    station = station_name.strip()
    if not station:
        return "Station"

    suffixes = (
        " Underground Station",
        " DLR Station",
        " Rail Station",
        " Tram Stop",
        " Station",
    )
    station_lower = station.lower()
    for suffix in suffixes:
        if station_lower.endswith(suffix.lower()):
            return station[: -len(suffix)].strip()
    return station


def readable_station_code(code):
    if not code:
        return code
    return code[:1].upper() + code[1:].lower()


def station_code(station_name):
    station = compact_station_name(station_name)
    ambiguous_code = AMBIGUOUS_STATION_CODES.get(station.lower())
    if ambiguous_code:
        return readable_station_code(ambiguous_code)

    words = [word for word in re.split(r"[^A-Za-z0-9]+", station.replace("&", " ")) if word]
    if not words:
        return station
    if len(words) == 1:
        code = words[0][:4]
    else:
        code = "".join(word[0].upper() for word in words)
    return readable_station_code(code)


def station_code_candidates(station_name):
    station = compact_station_name(station_name)
    words = [word for word in re.split(r"[^A-Za-z0-9]+", station.replace("&", " ")) if word]
    base = station_code(station_name)
    yield base
    joined = "".join(words)
    if joined:
        for length in range(3, 7):
            yield readable_station_code(joined[:length])
    if len(words) > 1:
        for last_length in range(2, 6):
            candidate = words[0][0] + words[-1][:last_length]
            yield readable_station_code(candidate[:6])
        initials = "".join(word[0] for word in words)
        for word in words:
            yield readable_station_code((initials + word[: 6 - len(initials)])[:6])


def ensure_unique_station_codes(stations):
    used = set()
    for station in sorted(stations, key=lambda item: item["name"]):
        code = ""
        for candidate in station_code_candidates(station["name"]):
            if 2 <= len(candidate) <= 6 and candidate not in used:
                code = candidate
                break
        if not code:
            base = station_code(station["name"])[:4] or "St"
            suffix = 2
            while True:
                candidate = readable_station_code((base + str(suffix))[:6])
                if candidate not in used:
                    code = candidate
                    break
                suffix += 1
        station["stationCode"] = code
        used.add(code)


def display_destination(value):
    value = re.sub(r"\s+", " ", value.strip())
    value = value.replace("Charing Cross", "Charing X")
    return value


def clean_station_suffix(value):
    value = re.sub(r"\s+", " ", value.strip())
    for suffix in (
        " Underground Station",
        " DLR Station",
        " Rail Station",
        " Tram Stop",
        " Station",
    ):
        if value.lower().endswith(suffix.lower()):
            return value[: -len(suffix)].strip()
    return value


def split_destinations(direction_towards):
    text = direction_towards.strip()
    if not text:
        return []
    text = re.sub(r"\bStation\b", "", text).strip()
    text = re.sub(r"\s+", " ", text)

    if " via " in text.lower():
        return [text]

    if " and " in text:
        return [part.strip() for part in text.split(" and ") if part.strip()]

    return [text]


def route_sequence_url(line_id, direction):
    path = f"https://api.tfl.gov.uk/Line/{urllib.parse.quote(line_id)}/Route/Sequence/{direction}"
    return path + "?serviceTypes=Regular"


def fetch_route_sequences(line_id, direction):
    request = urllib.request.Request(
        route_sequence_url(line_id, direction),
        headers={"User-Agent": "tube-widget-index-generator/1.0"},
    )
    for attempt in range(4):
        try:
            with urllib.request.urlopen(request, timeout=20) as response:
                return json.loads(response.read().decode("utf-8"))
        except urllib.error.HTTPError as error:
            if error.code != 429 and error.code < 500:
                raise
            if attempt == 3:
                raise
            retry_after = error.headers.get("Retry-After")
            delay = int(retry_after) if retry_after and retry_after.isdigit() else 2 ** attempt
            time.sleep(delay)


def sequence_stops(sequence):
    stops = []
    for stop in sequence.get("stopPoint", []):
        stop_id = stop.get("id", "").strip()
        name = clean_station_suffix(stop.get("name", ""))
        if stop_id and name:
            stops.append({"id": stop_id, "name": name, "searchName": normalize(name)})
    return stops


def stitch_sequence_paths(sequences):
    by_id = {sequence.get("branchId"): sequence for sequence in sequences}
    roots = [sequence for sequence in sequences if not sequence.get("prevBranchIds")]
    paths = []

    def walk(sequence, path_stops, seen):
        branch_id = sequence.get("branchId")
        if branch_id in seen:
            return

        stops = sequence_stops(sequence)
        if path_stops and stops and path_stops[-1]["id"] == stops[0]["id"]:
            stops = stops[1:]
        next_path = path_stops + stops
        next_ids = sequence.get("nextBranchIds") or []
        if not next_ids:
            if next_path:
                paths.append(next_path)
            return

        for next_id in next_ids:
            next_sequence = by_id.get(next_id)
            if next_sequence:
                walk(next_sequence, next_path, seen | {branch_id})

    for root in roots:
        walk(root, [], set())

    return paths


def build_route_atlas(line_ids):
    atlas = defaultdict(dict)
    for line_id in sorted(line_ids):
        for direction in ("inbound", "outbound"):
            try:
                data = fetch_route_sequences(line_id, direction)
            except Exception as error:
                print(f"warning: could not fetch route sequence for {line_id} {direction}: {error}", file=sys.stderr)
                continue
            paths = stitch_sequence_paths(data.get("stopPointSequences", []))
            if paths:
                atlas[line_id][direction] = paths
    return atlas


def token_parts(token):
    text = normalize(token)
    text = text.replace("charing x", "charing cross")
    text = re.sub(r"\bcx\b", "charing cross", text)
    parts = re.split(r"\s+via\s+|\s+or\s+|\s*,\s*|\s+and\s+", text)
    return [part.strip() for part in parts if part.strip()]


def station_name_matches_part(station_name, part):
    return re.search(r"(^|\s)" + re.escape(part) + r"($|\s)", station_name) is not None


def path_matches_route(path, stop_index, match_tokens):
    if not match_tokens:
        return True

    downstream_names = [stop["searchName"] for stop in path[stop_index + 1 :]]
    for token in match_tokens:
        parts = token_parts(token)
        if parts and all(any(station_name_matches_part(name, part) for name in downstream_names) for part in parts):
            return True
    return False


def destination_filter_for_option(option, atlas):
    line_paths = atlas.get(option["lineId"], {})
    paths = []
    for path in line_paths.get(option["direction"], []):
        paths.append(path)
    for direction, direction_paths in line_paths.items():
        if direction == option["direction"]:
            continue
        for path in direction_paths:
            paths.append(path)
    destinations = []
    seen = set()

    def add(name):
        normalized = normalize(name)
        if normalized and normalized not in seen:
            seen.add(normalized)
            destinations.append(normalized)

    for token in option.get("matchTokens", []):
        add(token)

    for path in paths:
        stop_index = next(
            (index for index, stop in enumerate(path) if stop["id"] == option["stopPointId"]),
            -1,
        )
        if stop_index < 0 or not path_matches_route(path, stop_index, option.get("matchTokens", [])):
            continue
        for stop in path[stop_index + 1 :]:
            add(stop["name"])

    return destinations


def csv_rows(zf, name):
    with zf.open(name) as stream:
        text = stream.read().decode("utf-8-sig")
    return list(csv.DictReader(text.splitlines()))


def read_inputs(zip_path):
    with zipfile.ZipFile(zip_path) as zf:
        stations = csv_rows(zf, "Stations.csv")
        platforms = csv_rows(zf, "Platforms.csv")
        services = csv_rows(zf, "PlatformServices.csv")
    return stations, platforms, services


def build_station_names(stations):
    names = {}
    for station in stations:
        station_id = station["UniqueId"].strip()
        name = station["Name"].strip()
        if station_id and name:
            names[station_id] = name
    return names


def build_platforms(platforms):
    by_id = {}
    for platform in platforms:
        by_id[platform["UniqueId"].strip()] = platform
    return by_id


def station_name_for(stop_id, station_names, services, platforms_by_id):
    for service in services:
        if service["StopAreaNaptanCode"].strip() != stop_id:
            continue
        platform = platforms_by_id.get(service["PlatformUniqueId"].strip())
        if not platform:
            continue
        station_id = platform["StationUniqueId"].strip()
        if station_id in station_names:
            return station_names[station_id]
    return stop_id


def direction_for(cardinal, destination):
    cardinal = cardinal.lower()
    destination = destination.lower()
    if "south" in cardinal or "morden" in destination or "battersea" in destination:
        return "inbound"
    if "north" in cardinal or "edgware" in destination or "high barnet" in destination:
        return "outbound"
    if "east" in cardinal:
        return "inbound"
    if "west" in cardinal:
        return "outbound"
    return "inbound"


def label_for(line_name, destination):
    return f"{line_name} to {display_destination(destination)}"


def selector_label(line_name, option_type, value):
    return f"{line_name} · {option_type} {display_destination(value)}"


def option_key(option):
    return (
        option["stopPointId"],
        option["lineId"],
        option["direction"],
        tuple(option["matchTokens"]),
        option["label"],
    )


def add_filter_stop(record, stop):
    token = stop["searchName"]
    if token not in record["_destinationSeen"]:
        record["_destinationSeen"].add(token)
        record["destinationFilter"].append(token)


def make_selector_option(line_id, line_name, mode, option_type, label, widget_label, stop_id, direction, match_tokens, platform_directions):
    return {
        "label": label,
        "widgetLabel": widget_label,
        "optionType": option_type,
        "stopPointId": stop_id,
        "lineId": line_id,
        "mode": mode,
        "direction": direction,
        "matchTokens": match_tokens,
        "platformDirections": platform_directions,
        "destinationFilter": [],
        "_destinationSeen": set(),
    }


def via_marker_for_path(path):
    names = {stop["searchName"] for stop in path}
    if "bank" in names and "london bridge" in names:
        return ("Bank", ["bank"])
    if "charing cross" in names or "embankment" in names:
        return ("Charing X", ["charing cross", "charing x", "cx"])
    return ("", [])


def route_options_for_stop(stop_id, stop_services, platforms_by_id):
    options = {}

    for service in stop_services:
        line_id = service["Line"].strip()
        if line_id not in INCLUDED_LINES:
            continue

        mode, line_name = INCLUDED_LINES[line_id]
        platform = platforms_by_id.get(service["PlatformUniqueId"].strip(), {})
        cardinal = platform.get("CardinalDirection", "").strip()
        destinations = split_destinations(service["DirectionTowards"].strip())

        for destination in destinations:
            option = {
                "label": label_for(line_name, destination),
                "stopPointId": stop_id,
                "lineId": line_id,
                "mode": mode,
                "direction": direction_for(cardinal, destination),
                "matchTokens": [normalize(destination)],
                "platformDirections": [cardinal] if cardinal else [],
            }
            options[option_key(option)] = option

    for explicit in EXPLICIT_ROUTE_OPTIONS.get(stop_id, []):
        options[option_key(explicit)] = explicit

    return sorted(options.values(), key=lambda option: option["label"])


def add_route_sequence_options(stop_id, options, route_atlas):
    existing_tokens = {
        (option["lineId"], token)
        for option in options.values()
        for token in option.get("matchTokens", [])
    }
    candidates = defaultdict(dict)

    for line_id, directions in route_atlas.items():
        if line_id not in INCLUDED_LINES:
            continue
        for direction, paths in directions.items():
            for path in paths:
                stop_index = next((index for index, stop in enumerate(path) if stop["id"] == stop_id), -1)
                if stop_index < 0 or stop_index >= len(path) - 1:
                    continue

                terminus = path[-1]
                terminus_token = terminus["searchName"]
                if (line_id, terminus_token) in existing_tokens:
                    continue
                signature = tuple(stop["id"] for stop in path[stop_index + 1 :])
                candidates[(line_id, terminus_token)][signature] = (direction, terminus)

    for (line_id, terminus_token), unique_paths in candidates.items():
        matches = list(unique_paths.values())
        if len(matches) != 1:
            continue
        direction, terminus = matches[0]
        mode, line_name = INCLUDED_LINES[line_id]
        option = {
            "label": label_for(line_name, terminus["name"]),
            "stopPointId": stop_id,
            "lineId": line_id,
            "mode": mode,
            "direction": direction,
            "matchTokens": [terminus_token],
            "platformDirections": [],
        }
        options[option_key(option)] = option
        existing_tokens.add((line_id, terminus_token))


def add_journey_destination_options(stop_id, options, route_atlas):
    journey_options = {}
    for line_id, directions in route_atlas.items():
        if line_id not in INCLUDED_LINES:
            continue
        mode, line_name = INCLUDED_LINES[line_id]
        destinations = {}
        for direction, paths in directions.items():
            for path in paths:
                stop_index = next((index for index, stop in enumerate(path) if stop["id"] == stop_id), -1)
                if stop_index < 0:
                    continue
                for target_index in range(stop_index + 1, len(path)):
                    target = path[target_index]
                    key = (line_id, target["searchName"])
                    record = destinations.setdefault(
                        key,
                        {
                            "label": label_for(line_name, target["name"]),
                            "stopPointId": stop_id,
                            "lineId": line_id,
                            "mode": mode,
                            "direction": direction,
                            "matchTokens": [target["searchName"]],
                            "platformDirections": set(),
                            "destinationFilter": [],
                            "_destinationSeen": set(),
                        },
                    )
                    if record["direction"] != direction:
                        record["direction"] = "inbound"
                    for service_stop in path[target_index:]:
                        token = service_stop["searchName"]
                        if token not in record["_destinationSeen"]:
                            record["_destinationSeen"].add(token)
                            record["destinationFilter"].append(token)

        for record in destinations.values():
            record.pop("_destinationSeen", None)
            record["platformDirections"] = sorted(record["platformDirections"])
            journey_options[option_key(record)] = record

    if journey_options:
        options.clear()
        options.update(journey_options)


def add_selector_options(stop_id, options, route_atlas):
    source_options = list(options.values())
    selector_options = {}
    platform_tokens = defaultdict(list)
    for option in source_options:
        for platform in option.get("platformDirections", []):
            if platform:
                platform_tokens[(option["lineId"], platform)].extend(option.get("matchTokens", []))

    paths_by_line = defaultdict(list)
    for line_id, directions in route_atlas.items():
        if line_id not in INCLUDED_LINES:
            continue
        for direction, paths in directions.items():
            for path in paths:
                stop_index = next((index for index, stop in enumerate(path) if stop["id"] == stop_id), -1)
                if stop_index >= 0 and stop_index < len(path) - 1:
                    paths_by_line[line_id].append((direction, path, stop_index))

    for line_id, path_rows in paths_by_line.items():
        mode, line_name = INCLUDED_LINES[line_id]

        stop_records = {}
        for direction, path, stop_index in path_rows:
            for target_index in range(stop_index + 1, len(path)):
                target = path[target_index]
                key = ("stop", line_id, target["searchName"])
                record = stop_records.setdefault(
                    key,
                    make_selector_option(
                        line_id,
                        line_name,
                        mode,
                        "stop",
                        selector_label(line_name, "Stop at", target["name"]),
                        label_for(line_name, target["name"]),
                        stop_id,
                        direction,
                        [target["searchName"]],
                        [],
                    ),
                )
                if record["direction"] != direction:
                    record["direction"] = "inbound"
                for service_stop in path[target_index:]:
                    add_filter_stop(record, service_stop)

        selector_options.update(stop_records)

        branch_candidates = defaultdict(dict)
        for direction, path, stop_index in path_rows:
            terminus = path[-1]
            signature = tuple(stop["id"] for stop in path[stop_index + 1 :])
            branch_candidates[terminus["searchName"]][signature] = (direction, path, stop_index, terminus)

        for terminus_token, signatures in branch_candidates.items():
            if len(signatures) == 1:
                direction, path, stop_index, terminus = next(iter(signatures.values()))
                key = ("branch", line_id, terminus_token)
                record = make_selector_option(
                    line_id,
                    line_name,
                    mode,
                    "branch",
                    selector_label(line_name, "Line/branch to", terminus["name"]),
                    label_for(line_name, terminus["name"]),
                    stop_id,
                    direction,
                    [terminus_token],
                    [],
                )
                for service_stop in path[stop_index + 1 :]:
                    add_filter_stop(record, service_stop)
                selector_options[key] = record
                continue

            for direction, path, stop_index, terminus in signatures.values():
                marker, tokens = via_marker_for_path(path[stop_index + 1 :])
                if not marker:
                    continue
                key = ("branch", line_id, terminus_token, marker)
                record = make_selector_option(
                    line_id,
                    line_name,
                    mode,
                    "branch",
                    selector_label(line_name, "Line/branch via", marker),
                    f"{line_name} via {marker}",
                    stop_id,
                    direction,
                    tokens,
                    [],
                )
                for service_stop in path[stop_index + 1 :]:
                    add_filter_stop(record, service_stop)
                selector_options[key] = record

        via_records = {}
        for direction, path, stop_index in path_rows:
            marker, tokens = via_marker_for_path(path[stop_index + 1 :])
            if not marker:
                continue
            key = ("branch", line_id, "via", marker)
            record = via_records.setdefault(
                key,
                make_selector_option(
                    line_id,
                    line_name,
                    mode,
                    "branch",
                    selector_label(line_name, "Line/branch via", marker),
                    f"{line_name} via {marker}",
                    stop_id,
                    direction,
                    tokens,
                    [],
                ),
            )
            if record["direction"] != direction:
                record["direction"] = "inbound"
            for service_stop in path[stop_index + 1 :]:
                add_filter_stop(record, service_stop)

        selector_options.update(via_records)

        for (platform_line_id, platform), tokens in platform_tokens.items():
            if platform_line_id != line_id:
                continue
            matching_rows = []
            for direction, path, stop_index in path_rows:
                downstream = path[stop_index + 1 :]
                if not tokens or any(
                        any(station_name_matches_part(stop["searchName"], part) for stop in downstream)
                        for token in tokens
                        for part in token_parts(token)):
                    matching_rows.append((direction, path, stop_index))

            if not matching_rows:
                continue
            direction = direction_for(platform, "")
            record = make_selector_option(
                line_id,
                line_name,
                mode,
                "direction",
                f"{line_name} · {platform}",
                f"{line_name} {platform}",
                stop_id,
                direction,
                [],
                [platform],
            )
            for row_direction, path, stop_index in matching_rows:
                if record["direction"] != row_direction:
                    record["direction"] = direction
                for service_stop in path[stop_index + 1 :]:
                    add_filter_stop(record, service_stop)
            selector_options[("direction", line_id, platform)] = record

    if selector_options:
        options.clear()
        for option in selector_options.values():
            option.pop("_destinationSeen", None)
            options[option_key(option)] = option


def build_index(zip_path):
    stations, platforms, services = read_inputs(zip_path)
    station_names = build_station_names(stations)
    platforms_by_id = build_platforms(platforms)
    route_atlas = build_route_atlas(INCLUDED_LINES.keys())

    services_by_stop = defaultdict(list)
    for service in services:
        stop_id = service["StopAreaNaptanCode"].strip()
        line_id = service["Line"].strip()
        if stop_id and line_id in INCLUDED_LINES:
            services_by_stop[stop_id].append(service)

    stations_by_name = {}
    for stop_id, stop_services in services_by_stop.items():
        route_options = {
            option_key(route): route
            for route in route_options_for_stop(stop_id, stop_services, platforms_by_id)
        }
        add_selector_options(stop_id, route_options, route_atlas)
        routes = sorted(route_options.values(), key=lambda option: option["label"])
        if not routes:
            continue
        name = station_name_for(stop_id, station_names, services, platforms_by_id)
        search_name = normalize(name)
        record = stations_by_name.setdefault(
            search_name,
            {
                "id": stop_id,
                "name": name,
                "searchName": search_name,
                "stationCode": station_code(name),
                "routes": [],
            },
        )
        if record["id"].startswith("910") and stop_id.startswith("940"):
            record["id"] = stop_id
        record["routes"].extend(routes)

    station_records = list(stations_by_name.values())
    ensure_unique_station_codes(station_records)
    for station in station_records:
        deduped = {option_key(route): route for route in station["routes"]}
        routes = sorted(deduped.values(), key=lambda option: option["label"])
        for route in routes:
            if not route.get("destinationFilter"):
                route["destinationFilter"] = destination_filter_for_option(route, route_atlas)
        station["routes"] = routes
    station_records.sort(key=lambda station: station["name"])
    return {
        "source": SOURCE_URL,
        "generatedAt": datetime.now(timezone.utc).isoformat(),
        "stations": station_records,
    }


def pool_destination_filters(index):
    filters = []
    filter_refs = {}
    for station in index["stations"]:
        for route in station["routes"]:
            destination_filter = tuple(route.get("destinationFilter", []))
            if destination_filter not in filter_refs:
                filter_refs[destination_filter] = len(filters)
                filters.append(list(destination_filter))
            route.pop("destinationFilter", None)
            route["destinationFilterRef"] = filter_refs[destination_filter]
    index["destinationFilters"] = filters
    return index


def main():
    if len(sys.argv) != 3:
        print("usage: generate_station_index.py <tfl-stationdata-detailed.zip> <output.json>", file=sys.stderr)
        return 2

    zip_path = Path(sys.argv[1])
    output_path = Path(sys.argv[2])
    index = pool_destination_filters(build_index(zip_path))
    output_path.parent.mkdir(parents=True, exist_ok=True)
    output_path.write_text(json.dumps(index, indent=2) + "\n", encoding="utf-8")
    print(f"Wrote {len(index['stations'])} stations to {output_path}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
