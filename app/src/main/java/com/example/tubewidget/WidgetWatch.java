package com.example.tubewidget;

final class WidgetWatch {
    final String station;
    final String stationCode;
    final String stopPointId;
    final String lineId;
    final String lineLabel;
    final String direction;
    final String branchFilter;
    final String platformFilter;
    final String destinationFilter;

    WidgetWatch(String station, String stopPointId, RouteOption routeOption) {
        this(station, "", stopPointId, routeOption);
    }

    WidgetWatch(String station, String stationCode, String stopPointId, RouteOption routeOption) {
        this(
                station,
                stationCode,
                routeOption.stopPointId.isEmpty() ? stopPointId : routeOption.stopPointId,
                routeOption.lineId,
                routeOption.widgetLabel,
                routeOption.direction,
                routeOption.branchFilter,
                routeOption.platformFilter,
                routeOption.destinationFilter);
    }

    WidgetWatch(String station, String stopPointId, String lineId, String lineLabel, String direction, String branchFilter) {
        this(station, "", stopPointId, lineId, lineLabel, direction, branchFilter, "", "");
    }

    WidgetWatch(String station, String stopPointId, String lineId, String lineLabel, String direction, String branchFilter, String platformFilter) {
        this(station, "", stopPointId, lineId, lineLabel, direction, branchFilter, platformFilter, "");
    }

    WidgetWatch(String station, String stopPointId, String lineId, String lineLabel, String direction, String branchFilter, String platformFilter, String destinationFilter) {
        this(station, "", stopPointId, lineId, lineLabel, direction, branchFilter, platformFilter, destinationFilter);
    }

    WidgetWatch(String station, String stationCode, String stopPointId, String lineId, String lineLabel, String direction, String branchFilter, String platformFilter, String destinationFilter) {
        this.station = station == null ? "" : station.trim();
        this.stationCode = stationCode == null ? "" : stationCode.trim();
        this.stopPointId = stopPointId == null ? "" : stopPointId.trim();
        this.lineId = lineId == null ? "" : lineId.trim().toLowerCase();
        this.lineLabel = lineLabel == null ? "" : lineLabel.trim();
        this.direction = direction == null || direction.trim().isEmpty()
                ? WidgetSettings.DEFAULT_DIRECTION
                : direction.trim().toLowerCase();
        this.branchFilter = branchFilter == null ? "" : branchFilter.trim().toLowerCase();
        this.platformFilter = platformFilter == null ? "" : platformFilter.trim().toLowerCase();
        this.destinationFilter = destinationFilter == null ? "" : destinationFilter.trim().toLowerCase();
    }

    boolean isValid() {
        return !station.isEmpty() && !stationCode.isEmpty() && !stopPointId.isEmpty() && !lineId.isEmpty() && !lineLabel.isEmpty();
    }
}
