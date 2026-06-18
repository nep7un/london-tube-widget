package com.example.tubewidget;

import android.app.Activity;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    private static final String TYPE_STOP = "stop";
    private static final String TYPE_BRANCH = "branch";
    private static final String TYPE_DIRECTION = "direction";

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private RowState[] rows;
    private Button addWatch;
    private Spinner etaFormatSpinner;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        TextView status = findViewById(R.id.status);
        Button save = findViewById(R.id.save);
        addWatch = findViewById(R.id.add_watch);
        etaFormatSpinner = findViewById(R.id.eta_format_spinner);
        setupEtaFormatSpinner();
        rows = new RowState[]{
                new RowState(
                        findViewById(R.id.watch_row_1),
                        findViewById(R.id.station_1),
                        findViewById(R.id.line_spinner_1),
                        findViewById(R.id.filter_type_spinner_1),
                        findViewById(R.id.filter_value_spinner_1),
                        null),
                new RowState(
                        findViewById(R.id.watch_row_2),
                        findViewById(R.id.station_2),
                        findViewById(R.id.line_spinner_2),
                        findViewById(R.id.filter_type_spinner_2),
                        findViewById(R.id.filter_value_spinner_2),
                        findViewById(R.id.remove_watch_2)),
                new RowState(
                        findViewById(R.id.watch_row_3),
                        findViewById(R.id.station_3),
                        findViewById(R.id.line_spinner_3),
                        findViewById(R.id.filter_type_spinner_3),
                        findViewById(R.id.filter_value_spinner_3),
                        findViewById(R.id.remove_watch_3))
        };

        List<WidgetWatch> watches = WidgetSettings.watches(this);
        for (int i = 0; i < rows.length; i++) {
            WidgetWatch watch = i < watches.size() ? watches.get(i) : null;
            rows[i].container.setVisibility(i == 0 || watch != null ? View.VISIBLE : View.GONE);
            setupRow(rows[i], watch, status);
        }
        updateAddButton();

        addWatch.setOnClickListener(view -> showNextRow());
        save.setOnClickListener(view -> saveRows(status));
    }

    private void setupRow(RowState row, WidgetWatch watch, TextView status) {
        row.station.setThreshold(2);
        row.station.setOnItemClickListener((parent, view, position, id) -> {
            row.selectedStation = (StationSuggestion) parent.getItemAtPosition(position);
            row.suppressStationDropdown = true;
            row.station.dismissDropDown();
            loadRouteOptions(row, row.selectedStation.id, null, status);
        });
        row.station.setOnFocusChangeListener((view, hasFocus) -> {
            if (hasFocus && !row.suppressStationDropdown) {
                String query = row.station.getText().toString().trim();
                if (query.length() >= 2) {
                    loadStationSuggestions(row, query);
                }
            }
        });
        row.station.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence text, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence text, int start, int before, int count) {
                String query = text.toString().trim();
                if (row.selectedStation != null && query.equals(row.selectedStation.name)) {
                    return;
                }

                row.selectedStation = null;
                row.suppressStationDropdown = false;
                row.routeLoadGeneration++;
                row.routeOptions = new ArrayList<>();
                if (query.isEmpty()) {
                    showPlaceholder(row.lineSpinner, "Station first", false);
                    showPlaceholder(row.filterTypeSpinner, "Filter type", false);
                    showValuePlaceholder(row, "Filter value", false);
                    row.station.dismissDropDown();
                    row.station.setAdapter(null);
                    return;
                }

                showPlaceholder(row.lineSpinner, "Select a station", false);
                showPlaceholder(row.filterTypeSpinner, "Filter type", false);
                showValuePlaceholder(row, "Filter value", false);
                if (query.length() < 2) {
                    row.station.dismissDropDown();
                    row.station.setAdapter(null);
                    return;
                }

                loadStationSuggestions(row, query);
            }

            @Override
            public void afterTextChanged(Editable editable) {
            }
        });

        row.lineSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (row.updatingSpinners) {
                    return;
                }
                populateFilterTypes(row, null);
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });
        row.filterTypeSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (row.updatingSpinners) {
                    return;
                }
                populateFilterValues(row, null);
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });

        row.filterValue.setThreshold(0);
        row.filterValue.setOnItemClickListener((parent, view, position, id) -> {
            row.selectedRoute = (RouteOption) parent.getItemAtPosition(position);
            row.suppressFilterDropdown = true;
            row.filterValue.dismissDropDown();
        });
        row.filterValue.setOnClickListener(view -> showFilterDropdown(row));
        row.filterValue.setOnFocusChangeListener((view, hasFocus) -> {
            if (hasFocus) {
                showFilterDropdown(row);
            }
        });
        row.filterValue.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence text, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence text, int start, int before, int count) {
                if (row.updatingSpinners) {
                    return;
                }
                String value = text.toString().trim();
                if (row.selectedRoute != null && value.equals(row.selectedRoute.label)) {
                    return;
                }
                row.selectedRoute = null;
                row.suppressFilterDropdown = false;
            }

            @Override
            public void afterTextChanged(Editable editable) {
            }
        });

        if (row.removeButton != null) {
            row.removeButton.setOnClickListener(view -> clearAndHideRow(row));
        }

        if (watch == null) {
            showPlaceholder(row.lineSpinner, "Station first", false);
            showPlaceholder(row.filterTypeSpinner, "Filter type", false);
            showValuePlaceholder(row, "Filter value", false);
            return;
        }

        row.station.setText(watch.station);
        loadRouteOptions(row, watch.stopPointId, watch, status);
    }

    private void saveRows(TextView status) {
        status.setText("Saving...");
        executor.execute(() -> {
            try {
                List<WidgetWatch> watches = new ArrayList<>();
                for (RowState row : rows) {
                    if (row.container.getVisibility() != View.VISIBLE) {
                        continue;
                    }

                    String stationText = row.station.getText().toString().trim();
                    if (stationText.isEmpty()) {
                        continue;
                    }

                    RouteOption routeOption = selectedRoute(row);
                    if (routeOption == null || routeOption.lineId.isEmpty()) {
                        throw new IllegalStateException("Missing route");
                    }

                    String stopPointId = row.selectedStation != null
                            ? row.selectedStation.id
                            : StaticStationRepository.get(this).resolveStationId(stationText);
                    if (stopPointId.isEmpty()) {
                        throw new IllegalStateException("Station not found");
                    }
                    String stationCode = row.selectedStation != null
                            ? row.selectedStation.stationCode
                            : StaticStationRepository.get(this).stationCodeFor(stopPointId, stationText);
                    watches.add(new WidgetWatch(stationText, stationCode, stopPointId, routeOption));
                }

                if (watches.isEmpty()) {
                    throw new IllegalStateException("No watches selected");
                }

                if (!WidgetSettings.saveWatchesImmediately(this, watches)) {
                    throw new IllegalStateException("Could not save settings");
                }
                WidgetSettings.saveEtaFormat(this, selectedEtaFormat());

                runOnUiThread(() -> {
                    status.setText("Saved.");
                    TubeWidgetProvider.refresh(this);
                });
            } catch (Exception exception) {
                runOnUiThread(() -> status.setText("Select at least one valid station and filter."));
            }
        });
    }

    private void setupEtaFormatSpinner() {
        List<EtaFormatChoice> formats = new ArrayList<>();
        formats.add(new EtaFormatChoice(WidgetSettings.ETA_FORMAT_ROUNDED, "Rounded, seconds under 60"));
        formats.add(new EtaFormatChoice(WidgetSettings.ETA_FORMAT_CLOCK, "Clock, e.g. 1:38"));
        etaFormatSpinner.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, formats));
        String savedFormat = WidgetSettings.etaFormat(this);
        for (int i = 0; i < formats.size(); i++) {
            if (formats.get(i).format.equals(savedFormat)) {
                etaFormatSpinner.setSelection(i);
                return;
            }
        }
    }

    private String selectedEtaFormat() {
        Object selected = etaFormatSpinner.getSelectedItem();
        if (selected instanceof EtaFormatChoice) {
            return ((EtaFormatChoice) selected).format;
        }
        return WidgetSettings.ETA_FORMAT_ROUNDED;
    }

    private void loadRouteOptions(RowState row, String stopPointId, WidgetWatch selectedWatch, TextView status) {
        int generation = ++row.routeLoadGeneration;
        status.setText("Loading options...");
        executor.execute(() -> {
            try {
                List<RouteOption> options = StaticStationRepository.get(this).routeOptionsForStation(stopPointId);
                runOnUiThread(() -> {
                    if (generation != row.routeLoadGeneration) {
                        return;
                    }
                    row.routeOptions = options;
                    if (options.isEmpty()) {
                        showPlaceholder(row.lineSpinner, "No lines found", false);
                        showPlaceholder(row.filterTypeSpinner, "Filter type", false);
                        showValuePlaceholder(row, "Filter value", false);
                        status.setText("No options found for that station.");
                        return;
                    }

                    populateLines(row, selectedWatch);
                    status.setText("Choose up to 3 watches.");
                });
            } catch (Exception exception) {
                runOnUiThread(() -> {
                    if (generation != row.routeLoadGeneration) {
                        return;
                    }
                    showPlaceholder(row.lineSpinner, "Could not load lines", false);
                    showPlaceholder(row.filterTypeSpinner, "Filter type", false);
                    showValuePlaceholder(row, "Filter value", false);
                    status.setText("Could not load options for that station.");
                });
            }
        });
    }

    private void populateLines(RowState row, WidgetWatch selectedWatch) {
        row.updatingSpinners = true;
        List<LineChoice> lines = lineChoices(row.routeOptions);
        row.lineSpinner.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, lines));
        row.lineSpinner.setEnabled(!lines.isEmpty());
        row.lineSpinner.setSelection(indexOfLine(lines, selectedWatch));
        row.updatingSpinners = false;
        populateFilterTypes(row, selectedWatch);
    }

    private void populateFilterTypes(RowState row, WidgetWatch selectedWatch) {
        LineChoice line = selectedLine(row);
        if (line == null) {
            showPlaceholder(row.filterTypeSpinner, "Filter type", false);
            showValuePlaceholder(row, "Filter value", false);
            return;
        }

        row.updatingSpinners = true;
        List<FilterTypeChoice> types = filterTypes(row.routeOptions, line.lineId);
        row.filterTypeSpinner.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, types));
        row.filterTypeSpinner.setEnabled(!types.isEmpty());
        row.filterTypeSpinner.setSelection(indexOfFilterType(types, selectedWatch));
        row.updatingSpinners = false;
        populateFilterValues(row, selectedWatch);
    }

    private void populateFilterValues(RowState row, WidgetWatch selectedWatch) {
        LineChoice line = selectedLine(row);
        FilterTypeChoice type = selectedFilterType(row);
        if (line == null || type == null) {
            showValuePlaceholder(row, "Filter value", false);
            return;
        }

        List<RouteOption> values = new ArrayList<>();
        for (RouteOption option : row.routeOptions) {
            if (line.lineId.equals(option.lineId) && type.type.equals(option.optionType)) {
                values.add(option);
            }
        }
        row.filterValueOptions = values;
        row.filterValue.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_dropdown_item_1line, values));
        row.filterValue.setEnabled(!values.isEmpty());
        int selectedIndex = indexOfRoute(values, selectedWatch);
        row.selectedRoute = selectedIndex >= 0 ? values.get(selectedIndex) : null;
        row.updatingSpinners = true;
        row.filterValue.setText(row.selectedRoute == null ? "" : row.selectedRoute.label, false);
        row.filterValue.setHint(values.isEmpty() ? "No values found" : "Filter value");
        row.updatingSpinners = false;
    }

    private void showPlaceholder(Spinner spinner, String label, boolean enabled) {
        spinner.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, new String[]{label}));
        spinner.setEnabled(enabled);
    }

    private void showValuePlaceholder(RowState row, String label, boolean enabled) {
        row.filterValueOptions = new ArrayList<>();
        row.selectedRoute = null;
        row.updatingSpinners = true;
        row.filterValue.setAdapter(null);
        row.filterValue.setHint(label);
        row.filterValue.setText("", false);
        row.filterValue.setEnabled(enabled);
        row.updatingSpinners = false;
    }

    private void loadStationSuggestions(RowState row, String query) {
        executor.execute(() -> {
            try {
                List<StationSuggestion> suggestions = StaticStationRepository.get(this).searchStations(query);
                runOnUiThread(() -> {
                    ArrayAdapter<StationSuggestion> adapter = new ArrayAdapter<>(
                            this,
                            android.R.layout.simple_dropdown_item_1line,
                            suggestions);
                    row.station.setAdapter(adapter);
                    String currentQuery = row.station.getText().toString().trim();
                    if (row.station.hasFocus()
                            && row.station.getWindowToken() != null
                            && !row.suppressStationDropdown
                            && currentQuery.equals(query)) {
                        row.station.showDropDown();
                    }
                });
            } catch (Exception ignored) {
                // Suggestions are helpful, not required. Saving still resolves the typed station.
            }
        });
    }

    private void showFilterDropdown(RowState row) {
        if (!row.filterValue.isEnabled() || row.filterValueOptions.isEmpty()) {
            return;
        }
        if (row.filterValue.getWindowToken() == null) {
            return;
        }
        row.suppressFilterDropdown = false;
        row.filterValue.showDropDown();
    }

    private void showNextRow() {
        for (RowState row : rows) {
            if (row.container.getVisibility() != View.VISIBLE) {
                row.container.setVisibility(View.VISIBLE);
                updateAddButton();
                return;
            }
        }
    }

    private void clearAndHideRow(RowState row) {
        row.container.setVisibility(View.GONE);
        row.station.setText("");
        row.selectedStation = null;
        row.routeOptions = new ArrayList<>();
        row.routeLoadGeneration++;
        showPlaceholder(row.lineSpinner, "Station first", false);
        showPlaceholder(row.filterTypeSpinner, "Filter type", false);
        showValuePlaceholder(row, "Filter value", false);
        updateAddButton();
    }

    private void updateAddButton() {
        int visible = 0;
        for (RowState row : rows) {
            if (row.container.getVisibility() == View.VISIBLE) {
                visible++;
            }
        }
        addWatch.setVisibility(visible >= WidgetSettings.MAX_WATCHES ? View.GONE : View.VISIBLE);
    }

    private RouteOption selectedRoute(RowState row) {
        if (row.selectedRoute != null) {
            return row.selectedRoute;
        }
        String typed = row.filterValue.getText().toString().trim();
        for (RouteOption option : row.filterValueOptions) {
            if (option.label.equalsIgnoreCase(typed)) {
                row.selectedRoute = option;
                return option;
            }
        }
        return null;
    }

    private LineChoice selectedLine(RowState row) {
        Object selected = row.lineSpinner.getSelectedItem();
        return selected instanceof LineChoice ? (LineChoice) selected : null;
    }

    private FilterTypeChoice selectedFilterType(RowState row) {
        Object selected = row.filterTypeSpinner.getSelectedItem();
        return selected instanceof FilterTypeChoice ? (FilterTypeChoice) selected : null;
    }

    private static List<LineChoice> lineChoices(List<RouteOption> options) {
        Map<String, LineChoice> choices = new LinkedHashMap<>();
        for (RouteOption option : options) {
            if (!option.lineId.isEmpty()) {
                choices.putIfAbsent(option.lineId, new LineChoice(option.lineId, lineNameFromWidgetLabel(option.widgetLabel)));
            }
        }
        return new ArrayList<>(choices.values());
    }

    private static List<FilterTypeChoice> filterTypes(List<RouteOption> options, String lineId) {
        Map<String, FilterTypeChoice> choices = new LinkedHashMap<>();
        for (RouteOption option : options) {
            if (!lineId.equals(option.lineId) || option.optionType.isEmpty()) {
                continue;
            }
            choices.putIfAbsent(option.optionType, new FilterTypeChoice(option.optionType));
        }
        return new ArrayList<>(choices.values());
    }

    private static int indexOfLine(List<LineChoice> lines, WidgetWatch watch) {
        if (watch == null) {
            return 0;
        }
        for (int i = 0; i < lines.size(); i++) {
            if (lines.get(i).lineId.equals(watch.lineId)) {
                return i;
            }
        }
        return 0;
    }

    private static int indexOfFilterType(List<FilterTypeChoice> types, WidgetWatch watch) {
        if (watch == null) {
            return 0;
        }
        for (int i = 0; i < types.size(); i++) {
            if (TYPE_BRANCH.equals(types.get(i).type) && !watch.branchFilter.isEmpty()) {
                return i;
            }
            if (TYPE_DIRECTION.equals(types.get(i).type) && !watch.platformFilter.isEmpty() && watch.branchFilter.isEmpty()) {
                return i;
            }
            if (TYPE_STOP.equals(types.get(i).type) && watch.branchFilter.isEmpty() && watch.platformFilter.isEmpty()) {
                return i;
            }
        }
        return 0;
    }

    private static int indexOfRoute(List<RouteOption> options, WidgetWatch watch) {
        if (watch == null) {
            return -1;
        }
        for (int i = 0; i < options.size(); i++) {
            RouteOption option = options.get(i);
            if (option.lineId.equals(watch.lineId)
                    && option.direction.equals(watch.direction)
                    && option.branchFilter.equals(watch.branchFilter)
                    && option.destinationFilter.equals(watch.destinationFilter)
                    && option.widgetLabel.equals(watch.lineLabel)) {
                return i;
            }
        }
        for (int i = 0; i < options.size(); i++) {
            RouteOption option = options.get(i);
            if (option.lineId.equals(watch.lineId)
                    && option.destinationFilter.equals(watch.destinationFilter)) {
                return i;
            }
        }
        return -1;
    }

    private static String lineNameFromWidgetLabel(String label) {
        String value = label == null ? "" : label.trim();
        int toIndex = value.indexOf(" to ");
        if (toIndex > 0) {
            return value.substring(0, toIndex);
        }
        int viaIndex = value.indexOf(" via ");
        if (viaIndex > 0) {
            return value.substring(0, viaIndex);
        }
        int spaceIndex = value.indexOf(' ');
        return spaceIndex > 0 ? value.substring(0, spaceIndex) : value;
    }

    private static final class RowState {
        final LinearLayout container;
        final AutoCompleteTextView station;
        final Spinner lineSpinner;
        final Spinner filterTypeSpinner;
        final AutoCompleteTextView filterValue;
        final Button removeButton;
        List<RouteOption> routeOptions = new ArrayList<>();
        List<RouteOption> filterValueOptions = new ArrayList<>();
        RouteOption selectedRoute;
        StationSuggestion selectedStation;
        boolean suppressStationDropdown;
        boolean suppressFilterDropdown;
        boolean updatingSpinners;
        int routeLoadGeneration;

        RowState(
                LinearLayout container,
                AutoCompleteTextView station,
                Spinner lineSpinner,
                Spinner filterTypeSpinner,
                AutoCompleteTextView filterValue,
                Button removeButton) {
            this.container = container;
            this.station = station;
            this.lineSpinner = lineSpinner;
            this.filterTypeSpinner = filterTypeSpinner;
            this.filterValue = filterValue;
            this.removeButton = removeButton;
        }
    }

    private static final class LineChoice {
        final String lineId;
        final String label;

        LineChoice(String lineId, String label) {
            this.lineId = lineId;
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    private static final class FilterTypeChoice {
        final String type;

        FilterTypeChoice(String type) {
            this.type = type;
        }

        @Override
        public String toString() {
            if (TYPE_STOP.equals(type)) {
                return "Stop at";
            }
            if (TYPE_BRANCH.equals(type)) {
                return "Line/branch";
            }
            if (TYPE_DIRECTION.equals(type)) {
                return "Direction";
            }
            return type;
        }
    }

    private static final class EtaFormatChoice {
        final String format;
        final String label;

        EtaFormatChoice(String format, String label) {
            this.format = format;
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }
}
