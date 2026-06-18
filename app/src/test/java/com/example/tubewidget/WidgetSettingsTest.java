package com.example.tubewidget;

import android.content.Context;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
public class WidgetSettingsTest {
    private Context context;

    @Before
    public void clearSettings() {
        context = RuntimeEnvironment.getApplication();
        WidgetSettings.prefs(context).edit().clear().commit();
    }

    @Test
    public void saveWatchesImmediatelyPersistsFilterFields() {
        RouteOption route = new RouteOption(
                "Northern to High Barnet",
                "Northern to High Barnet",
                "stop",
                "940GZZLUTCR",
                "northern",
                "tube",
                "northbound",
                "high barnet",
                "northbound",
                "high barnet|kentish town|archway|east finchley|finchley central");
        WidgetWatch watch = new WidgetWatch("Tottenham Court Road", "TCR", "940GZZLUTCR", route);

        assertTrue(WidgetSettings.saveWatchesImmediately(context, Collections.singletonList(watch)));

        List<WidgetWatch> saved = WidgetSettings.watches(context);
        assertEquals(1, saved.size());
        assertEquals("high barnet", saved.get(0).branchFilter);
        assertEquals("northbound", saved.get(0).platformFilter);
        assertEquals(
                "high barnet|kentish town|archway|east finchley|finchley central",
                saved.get(0).destinationFilter);
    }

    @Test
    public void etaFormatDefaultsToRoundedAndCanSaveClock() {
        assertEquals(WidgetSettings.ETA_FORMAT_ROUNDED, WidgetSettings.etaFormat(context));

        WidgetSettings.saveEtaFormat(context, WidgetSettings.ETA_FORMAT_CLOCK);

        assertEquals(WidgetSettings.ETA_FORMAT_CLOCK, WidgetSettings.etaFormat(context));
    }
}
