package com.example.tubewidget;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;

import org.junit.Assume;
import org.junit.Test;
import org.junit.experimental.categories.Category;
import org.junit.runner.RunWith;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.io.File;
import java.io.FileOutputStream;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertTrue;

@Category(VisualRegressionTest.class)
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class WidgetScreenshotTest {
    private static final int PREVIEW_WIDGET_HEIGHT_PX = 124;
    private static final int PREVIEW_WIDGET_PADDING_PX = 3;
    private static final int PREVIEW_IMAGE_HEIGHT_PX = 118;
    private static final int[] DEFAULT_PREVIEW_WIDTHS = {320, 420, 500, 600, 1080};

    @Test
    public void generateWidgetBoardPreviewPng() throws Exception {
        Assume.assumeTrue(
                "Set RUN_WIDGET_SCREENSHOT=true to generate app/build/reports/widget-screenshots/widget-board-preview.png",
                Boolean.getBoolean("RUN_WIDGET_SCREENSHOT"));

        List<WidgetWatch> twoRowWatches = Arrays.asList(
                new WidgetWatch(
                        "Totteridge & Whetstone",
                        "Tw",
                        "940GZZLUTAW",
                        "northern",
                        "Northern via Charing X",
                        "inbound",
                        "charing cross",
                        "",
                        ""),
                new WidgetWatch(
                        "Tottenham Court Road",
                        "Tcr",
                        "940GZZLUTCR",
                        "northern",
                        "Northern to High Barnet",
                        "outbound",
                        "high barnet",
                        "",
                        ""));
        List<String> twoRowEtas = Arrays.asList("3 mins", "45 secs");

        List<WidgetWatch> maxRowsWatches = Arrays.asList(
                new WidgetWatch(
                        "Tottenham Court Road",
                        "Tcr",
                        "940GZZLUTCR",
                        "central",
                        "Central to Ealing Broadway",
                        "inbound",
                        "ealing broadway",
                        "",
                        ""),
                twoRowWatches.get(0),
                new WidgetWatch(
                        "Brixton",
                        "Brix",
                        "940GZZLUBXN",
                        "victoria",
                        "Victoria to Walthamstow Central",
                        "inbound",
                        "walthamstow central",
                        "",
                        ""));
        List<String> maxRowsEtas = Arrays.asList("1:38", "3 mins", "...");

        List<WidgetWatch> longRouteWatches = Arrays.asList(
                twoRowWatches.get(0),
                twoRowWatches.get(1),
                new WidgetWatch(
                        "Brixton",
                        "Brix",
                        "940GZZLUBXN",
                        "victoria",
                        "Victoria to Walthamstow Central",
                        "inbound",
                        "walthamstow central",
                        "",
                        ""));
        List<String> longRouteEtas = Arrays.asList("4 mins", "1:38", "45 secs");

        List<WidgetWatch> nineteenSecondWatches = Arrays.asList(
                new WidgetWatch(
                        "Tottenham Court Road",
                        "Tcr",
                        "940GZZLUTCR",
                        "central",
                        "Central to Ealing Broadway",
                        "inbound",
                        "ealing broadway",
                        "",
                        ""));
        List<String> nineteenSecondEtas = Arrays.asList("19 secs");

        File outputDir = new File("build/reports/widget-screenshots");
        for (int width : previewWidths()) {
            writeScenario(
                    twoRowWatches,
                    twoRowEtas,
                    width,
                    outputDir,
                    "widget-board-" + width + "px-preview.png",
                    "widget-board-" + width + "px-raw-render.png");
            writeScenario(
                    maxRowsWatches,
                    maxRowsEtas,
                    width,
                    outputDir,
                    "widget-board-" + width + "px-max3-preview.png",
                    "widget-board-" + width + "px-max3-raw-render.png");
        }
        writeScenario(
                longRouteWatches,
                longRouteEtas,
                1080,
                outputDir,
                "widget-board-1080px-long-route-preview.png",
                "widget-board-1080px-long-route-raw-render.png");
        writeScenario(
                nineteenSecondWatches,
                nineteenSecondEtas,
                1080,
                outputDir,
                "widget-board-1080px-19s-preview.png",
                "widget-board-1080px-19s-raw-render.png");
    }

    private static void writeScenario(
            List<WidgetWatch> watches,
            List<String> etas,
            int previewWidth,
            File outputDir,
            String previewName,
            String rawName) throws Exception {
        int rendererWidth = TubeWidgetProvider.bitmapWidthForDp(previewWidth);
        Bitmap rawBoard = TubeWidgetProvider.renderEtaBitmap(watches, etas, rendererWidth);
        Bitmap widgetPreview = renderWidgetSizedPreview(rawBoard, previewWidth);
        assertContainsVisibleOrangePixels(rawBoard, 1000);
        assertContainsVisibleOrangePixels(widgetPreview, 50);

        writePng(widgetPreview, new File(outputDir, previewName));
        writePng(rawBoard, new File(outputDir, rawName));
    }

    private static Bitmap renderWidgetSizedPreview(Bitmap rawBoard, int previewWidth) {
        Bitmap preview = Bitmap.createBitmap(
                previewWidth,
                PREVIEW_WIDGET_HEIGHT_PX,
                Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(preview);
        canvas.drawColor(Color.rgb(0, 0, 0));

        Paint imagePaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        RectF destination = new RectF(
                PREVIEW_WIDGET_PADDING_PX,
                PREVIEW_WIDGET_PADDING_PX,
                previewWidth - PREVIEW_WIDGET_PADDING_PX,
                PREVIEW_WIDGET_PADDING_PX + PREVIEW_IMAGE_HEIGHT_PX);
        canvas.drawBitmap(rawBoard, null, destination, imagePaint);

        Paint smallTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        smallTextPaint.setColor(Color.rgb(251, 124, 0));
        smallTextPaint.setTextSize(6f);
        smallTextPaint.setAlpha(190);
        canvas.drawText("Updated 17:35", previewWidth - 74f, 10f, smallTextPaint);
        return preview;
    }

    private static int[] previewWidths() {
        String customWidth = System.getProperty("WIDGET_SCREENSHOT_WIDTH", "").trim();
        if (customWidth.isEmpty()) {
            return DEFAULT_PREVIEW_WIDTHS;
        }
        return new int[]{Integer.parseInt(customWidth)};
    }

    private static void writePng(Bitmap bitmap, File output) throws Exception {
        File parent = output.getParentFile();
        if (parent != null && !parent.exists()) {
            assertTrue(parent.mkdirs());
        }

        try (FileOutputStream stream = new FileOutputStream(output)) {
            assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream));
        }
        assertTrue(output.isFile());
        assertTrue(output.length() > 0);
    }

    private static void assertContainsVisibleOrangePixels(Bitmap bitmap, int minimumPixels) {
        int visiblePixels = 0;
        for (int y = 0; y < bitmap.getHeight(); y++) {
            for (int x = 0; x < bitmap.getWidth(); x++) {
                int pixel = bitmap.getPixel(x, y);
                int alpha = (pixel >>> 24) & 0xff;
                int red = (pixel >>> 16) & 0xff;
                int green = (pixel >>> 8) & 0xff;
                if (alpha > 0 && red > 200 && green > 80) {
                    visiblePixels++;
                }
            }
        }
        assertTrue("Widget screenshot should contain visible orange matrix pixels", visiblePixels > minimumPixels);
    }
}
