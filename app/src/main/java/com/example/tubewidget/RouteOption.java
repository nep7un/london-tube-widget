package com.example.tubewidget;

final class RouteOption {
    final String label;
    final String widgetLabel;
    final String optionType;
    final String stopPointId;
    final String lineId;
    final String mode;
    final String direction;
    final String branchFilter;
    final String platformFilter;
    final String destinationFilter;

    RouteOption(String label) {
        this(label, "", "", "", "", "", WidgetSettings.DEFAULT_DIRECTION, "", "", "");
    }

    RouteOption(String label, String lineId, String direction, String branchFilter) {
        this(label, "", "", "", lineId, "", direction, branchFilter, "", "");
    }

    RouteOption(String label, String stopPointId, String lineId, String mode, String direction, String branchFilter) {
        this(label, "", "", stopPointId, lineId, mode, direction, branchFilter, "", "");
    }

    RouteOption(String label, String stopPointId, String lineId, String mode, String direction, String branchFilter, String platformFilter) {
        this(label, "", "", stopPointId, lineId, mode, direction, branchFilter, platformFilter, "");
    }

    RouteOption(String label, String stopPointId, String lineId, String mode, String direction, String branchFilter, String platformFilter, String destinationFilter) {
        this(label, "", "", stopPointId, lineId, mode, direction, branchFilter, platformFilter, destinationFilter);
    }

    RouteOption(String label, String widgetLabel, String optionType, String stopPointId, String lineId, String mode, String direction, String branchFilter, String platformFilter, String destinationFilter) {
        this.label = label;
        this.widgetLabel = widgetLabel == null || widgetLabel.trim().isEmpty() ? label : widgetLabel;
        this.optionType = optionType == null ? "" : optionType;
        this.stopPointId = stopPointId == null ? "" : stopPointId;
        this.lineId = lineId;
        this.mode = mode == null ? "" : mode;
        this.direction = direction == null || direction.isEmpty() ? WidgetSettings.DEFAULT_DIRECTION : direction;
        this.branchFilter = branchFilter == null ? "" : branchFilter;
        this.platformFilter = platformFilter == null ? "" : platformFilter;
        this.destinationFilter = destinationFilter == null ? "" : destinationFilter;
    }

    @Override
    public String toString() {
        return label;
    }
}
