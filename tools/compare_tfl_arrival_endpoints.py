#!/usr/bin/env python3
"""Compare TfL arrival endpoints for a selected station/line/filter.

This is intentionally separate from app code. It helps investigate whether a
line-specific arrivals endpoint returns useful predictions that the StopPoint
arrivals endpoint does not return at the same moment.
"""

import argparse
import json
import re
import sys
import time
import urllib.parse
import urllib.request
from datetime import datetime, timedelta


DEFAULT_DESTINATION_FILTER = (
    "woodside park|west finchley|finchley central|east finchley|highgate|archway|"
    "tufnell park|kentish town|camden town|euston|king's cross st. pancras|angel|"
    "old street|moorgate|bank|london bridge|borough|elephant & castle|kennington|"
    "oval|stockwell|clapham north|clapham common|clapham south|balham|tooting bec|"
    "tooting broadway|colliers wood|south wimbledon|morden"
)


def normalize(value):
    text = (value or "").lower().replace("&amp;", "&")
    text = text.replace("charing x", "charing cross")
    text = re.sub(r"\bcx\b", "charing cross", text)
    for suffix in (
        " underground station",
        " dlr station",
        " rail station",
        " tram stop",
        " station",
    ):
        text = text.replace(suffix, "")
    text = re.sub(r"[^a-z0-9]+", " ", text).strip()
    return re.sub(r"\s+", " ", text)


def contains_token(text, token):
    needle = normalize(token)
    return bool(needle) and f" {needle} " in f" {normalize(text)} "


def destination_only(value):
    return re.sub(r"\s+via\s+.*$", "", value or "", flags=re.IGNORECASE).strip()


def arrival_matches(arrival, line_id, branch_filter, destination_filter):
    if normalize(arrival.get("lineId")) != normalize(line_id):
        return False

    arrival_text = " ".join(
        [
            arrival.get("platformName", ""),
            arrival.get("towards", ""),
            arrival.get("destinationName", ""),
        ]
    )
    branch_match = any(
        contains_token(arrival_text, token)
        for token in branch_filter.split("|")
        if token.strip()
    )
    if branch_filter and not branch_match:
        return False

    destination_text = " ".join(
        [
            destination_only(arrival.get("towards", "")),
            arrival.get("destinationName", ""),
        ]
    )
    destination_match = any(
        contains_token(destination_text, token)
        for token in destination_filter.split("|")
        if token.strip()
    )
    return not destination_filter or destination_match


def fetch_json(url):
    request = urllib.request.Request(url, headers={"User-Agent": "tube-widget-poc/1.0"})
    with urllib.request.urlopen(request, timeout=20) as response:
        return json.loads(response.read().decode("utf-8"))


def add_key(url, api_key):
    if not api_key:
        return url
    separator = "&" if "?" in url else "?"
    return f"{url}{separator}app_key={urllib.parse.quote(api_key)}"


def summarize_endpoint(name, url, arrivals, args):
    matches = [
        arrival
        for arrival in arrivals
        if arrival_matches(arrival, args.line, args.branch_filter, args.destination_filter)
    ]
    print(f"\n{name}")
    print(url)
    print(f"total arrivals: {len(arrivals)}")
    print(f"matching arrivals: {len(matches)}")
    rows = matches if args.only_matches else arrivals
    for arrival in sorted(rows, key=lambda item: item.get("timeToStation", 999999))[: args.limit]:
        marker = "*" if arrival in matches else " "
        print(
            f"{marker} {arrival.get('timeToStation', '?'):>4}s | "
            f"{arrival.get('direction', ''):<8} | "
            f"{arrival.get('platformName', ''):<30} | "
            f"{arrival.get('towards', ''):<24} | "
            f"{arrival.get('destinationName', '')}"
        )
    return matches


def minutes_from_midnight(hour, minute):
    hour = int(hour)
    minute = int(minute)
    return hour * 60 + minute


def schedule_applies_today(schedule_name, weekday):
    name = (schedule_name or "").lower()
    if "monday - thursday" in name or "monday-thursday" in name:
        return weekday in (0, 1, 2, 3)
    if "monday - friday" in name or "monday-friday" in name:
        return weekday in (0, 1, 2, 3, 4)
    if "friday" in name:
        return weekday == 4
    if "saturday" in name:
        return weekday == 5
    if "sunday" in name:
        return weekday == 6
    return True


def summarize_timetable(url, response, args):
    print("\nScheduled timetable")
    print(url)
    timetable = response.get("timetable", {})
    routes = timetable.get("routes", [])
    if not routes:
        disambiguation = response.get("disambiguation", {}).get("disambiguationOptions", [])
        print("no timetable route returned")
        for option in disambiguation:
            print(f"- {option.get('description', '')}: {option.get('uri', '')}")
        return []

    via_interval_ids = set()
    for route in routes:
        for station_interval in route.get("stationIntervals", []):
            interval_id = str(station_interval.get("id", ""))
            stop_ids = {interval.get("stopId", "") for interval in station_interval.get("intervals", [])}
            if not args.via_stop or args.via_stop in stop_ids:
                via_interval_ids.add(interval_id)

    now = datetime.now()
    weekday = now.weekday()
    now_minutes = now.hour * 60 + now.minute + now.second / 60.0
    upcoming = []
    for route in routes:
        for schedule in route.get("schedules", []):
            if not schedule_applies_today(schedule.get("name", ""), weekday):
                continue
            for journey in schedule.get("knownJourneys", []):
                interval_id = str(journey.get("intervalId", ""))
                if via_interval_ids and interval_id not in via_interval_ids:
                    continue
                departure_minutes = minutes_from_midnight(journey.get("hour", 0), journey.get("minute", 0))
                while departure_minutes < now_minutes:
                    departure_minutes += 24 * 60
                due_minutes = departure_minutes - now_minutes
                departure = (now.replace(hour=0, minute=0, second=0, microsecond=0)
                             + timedelta(minutes=departure_minutes))
                upcoming.append((due_minutes, departure, interval_id, schedule.get("name", "")))

    upcoming.sort(key=lambda item: item[0])
    for due_minutes, departure, interval_id, schedule_name in upcoming[: args.limit]:
        print(
            f"* {int(round(due_minutes * 60)):>4}s | "
            f"{departure.strftime('%H:%M')} | "
            f"interval={interval_id:<3} | {schedule_name}"
        )
    if not upcoming:
        print("no scheduled journeys matched the via-stop filter")
    return upcoming


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--stop-point", default="940GZZLUTAW")
    parser.add_argument("--to-stop", default="940GZZLUMDN")
    parser.add_argument("--via-stop", default="940GZZLUBNK")
    parser.add_argument("--line", default="northern")
    parser.add_argument("--direction", default="inbound")
    parser.add_argument("--branch-filter", default="bank")
    parser.add_argument("--destination-filter", default=DEFAULT_DESTINATION_FILTER)
    parser.add_argument("--api-key", default="")
    parser.add_argument("--limit", type=int, default=20)
    parser.add_argument("--repeat", type=int, default=1)
    parser.add_argument("--sleep", type=int, default=30)
    parser.add_argument("--only-matches", action="store_true")
    args = parser.parse_args()

    base = "https://api.tfl.gov.uk"
    endpoints = [
        (
            "StopPoint arrivals",
            f"{base}/StopPoint/{urllib.parse.quote(args.stop_point)}/Arrivals",
        ),
        (
            "Line arrivals by direction",
            f"{base}/Line/{urllib.parse.quote(args.line)}/Arrivals/"
            f"{urllib.parse.quote(args.stop_point)}?direction={urllib.parse.quote(args.direction)}",
        ),
        (
            "Line arrivals without direction",
            f"{base}/Line/{urllib.parse.quote(args.line)}/Arrivals/"
            f"{urllib.parse.quote(args.stop_point)}",
        ),
    ]
    timetable_url = (
        f"{base}/Line/{urllib.parse.quote(args.line)}/Timetable/"
        f"{urllib.parse.quote(args.stop_point)}/to/{urllib.parse.quote(args.to_stop)}"
    )

    for attempt in range(args.repeat):
        if args.repeat > 1:
            print(f"\n=== sample {attempt + 1}/{args.repeat} ===")
        for name, url in endpoints:
            final_url = add_key(url, args.api_key)
            try:
                arrivals = fetch_json(final_url)
                summarize_endpoint(name, final_url, arrivals, args)
            except Exception as error:
                print(f"\n{name}\n{final_url}\nERROR: {error}", file=sys.stderr)
        final_timetable_url = add_key(timetable_url, args.api_key)
        try:
            summarize_timetable(final_timetable_url, fetch_json(final_timetable_url), args)
        except Exception as error:
            print(f"\nScheduled timetable\n{final_timetable_url}\nERROR: {error}", file=sys.stderr)
        if attempt + 1 < args.repeat:
            time.sleep(args.sleep)


if __name__ == "__main__":
    main()
