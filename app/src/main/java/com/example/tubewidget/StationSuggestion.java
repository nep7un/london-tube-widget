package com.example.tubewidget;

final class StationSuggestion {
    final String id;
    final String name;
    final String stationCode;

    StationSuggestion(String id, String name) {
        this(id, name, "");
    }

    StationSuggestion(String id, String name, String stationCode) {
        this.id = id;
        this.name = name;
        this.stationCode = stationCode == null ? "" : stationCode.trim();
    }

    @Override
    public String toString() {
        return name;
    }
}
