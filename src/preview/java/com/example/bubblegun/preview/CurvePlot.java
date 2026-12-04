package com.example.bubblegun.preview;

import javax.imageio.ImageIO;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Records animation channels over time and draws them as a chart: a smooth animation draws smooth curves, and any
 * jump or kink (a sudden change of speed) is easy to spot. Each series gets its own band, scaled to its own
 * range so small and large motions are equally visible; markers show where the script switches moves.
 */
final class CurvePlot {

    private static final int WIDTH = 1200;
    private static final int BAND_HEIGHT = 70;
    private static final int MARGIN_LEFT = 20;
    private static final int MARGIN_RIGHT = 250;
    private static final int MARGIN_TOP = 30;
    private static final int MARGIN_BOTTOM = 40;
    private static final Color[] COLORS = {
            new Color(0x4FC3F7), new Color(0xFFB74D), new Color(0x81C784), new Color(0xE57373),
            new Color(0xBA68C8), new Color(0xFFF176), new Color(0x4DB6AC), new Color(0xF06292),
    };

    private record Marker(float time, String label) {
    }

    private final String title;
    private final Map<String, List<float[]>> series = new LinkedHashMap<>();
    private final List<Marker> markers = new ArrayList<>();

    CurvePlot(String title) {
        this.title = title;
    }

    /** Adds a value of a series at a time. */
    void add(String name, float time, float value) {
        series.computeIfAbsent(name, ignored -> new ArrayList<>()).add(new float[] {time, value});
    }

    /** Marks a moment (a move starting). */
    void mark(float time, String label) {
        markers.add(new Marker(time, label));
    }

    /**
     * The largest change of speed between two steps of any series, relative to its range: a rough number for how
     * abrupt the roughest moment is (smaller is smoother).
     */
    String roughness() {
        StringBuilder report = new StringBuilder();
        for (Map.Entry<String, List<float[]>> entry : series.entrySet()) {
            List<float[]> points = entry.getValue();
            float[] range = range(points);
            float span = Math.max(1.0e-4f, range[1] - range[0]);
            float worst = 0.0f;
            float worstTime = 0.0f;
            for (int i = 2; i < points.size(); i++) {
                float[] a = points.get(i - 2);
                float[] b = points.get(i - 1);
                float[] c = points.get(i);
                float step = (c[1] - b[1]) - (b[1] - a[1]);
                if (Math.abs(step) / span > worst) {
                    worst = Math.abs(step) / span;
                    worstTime = b[0];
                }
            }
            report.append(String.format("  %-22s worst speed change %.3f at t=%.1f%n", entry.getKey(), worst,
                    worstTime));
        }
        return report.toString();
    }

    /**
     * Draws the chart.
     *
     * @throws IOException if the file cannot be written
     */
    void write(Path file) throws IOException {
        int height = MARGIN_TOP + MARGIN_BOTTOM + BAND_HEIGHT * Math.max(1, series.size());
        BufferedImage image = new BufferedImage(WIDTH, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(new Color(0x1B1F2A));
            g.fillRect(0, 0, WIDTH, height);
            float start = Float.MAX_VALUE;
            float end = -Float.MAX_VALUE;
            for (List<float[]> points : series.values()) {
                for (float[] point : points) {
                    start = Math.min(start, point[0]);
                    end = Math.max(end, point[0]);
                }
            }
            if (end <= start) {
                end = start + 1.0f;
            }
            int plotWidth = WIDTH - MARGIN_LEFT - MARGIN_RIGHT;
            int plotHeight = height - MARGIN_TOP - MARGIN_BOTTOM;
            g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 11));
            for (Marker marker : markers) {
                int x = MARGIN_LEFT + Math.round((marker.time() - start) / (end - start) * plotWidth);
                g.setColor(new Color(0x39414F));
                g.drawLine(x, MARGIN_TOP, x, MARGIN_TOP + plotHeight);
                g.setColor(new Color(0x8A93A3));
                g.drawString(marker.label(), x + 2, height - MARGIN_BOTTOM + 14 + (markers.indexOf(marker) % 2) * 13);
            }
            int index = 0;
            for (Map.Entry<String, List<float[]>> entry : series.entrySet()) {
                Color color = COLORS[index % COLORS.length];
                float[] range = range(entry.getValue());
                float span = Math.max(1.0e-4f, range[1] - range[0]);
                int band = BAND_HEIGHT - 12;
                int top = MARGIN_TOP + index * BAND_HEIGHT + 6;
                g.setColor(new Color(0x262C3A));
                g.drawLine(MARGIN_LEFT, top + band + 6, MARGIN_LEFT + plotWidth, top + band + 6);
                g.setColor(color);
                g.setStroke(new BasicStroke(1.6f));
                int lastX = -1;
                int lastY = -1;
                for (float[] point : entry.getValue()) {
                    int x = MARGIN_LEFT + Math.round((point[0] - start) / (end - start) * plotWidth);
                    int y = top + band - Math.round((point[1] - range[0]) / span * band);
                    if (lastX >= 0) {
                        g.drawLine(lastX, lastY, x, y);
                    }
                    lastX = x;
                    lastY = y;
                }
                g.drawString(String.format("%s  [%.2f .. %.2f]", entry.getKey(), range[0], range[1]),
                        WIDTH - MARGIN_RIGHT + 10, top + band / 2 + 4);
                index++;
            }
            g.setColor(Color.WHITE);
            g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 14));
            g.drawString(title, MARGIN_LEFT, 20);
        } finally {
            g.dispose();
        }
        Files.createDirectories(file.toAbsolutePath().getParent());
        if (!ImageIO.write(image, "png", file.toFile())) {
            throw new IOException("No PNG writer");
        }
    }

    private static float[] range(List<float[]> points) {
        float low = Float.MAX_VALUE;
        float high = -Float.MAX_VALUE;
        for (float[] point : points) {
            low = Math.min(low, point[1]);
            high = Math.max(high, point[1]);
        }
        return points.isEmpty() ? new float[] {0.0f, 1.0f} : new float[] {low, high};
    }
}
