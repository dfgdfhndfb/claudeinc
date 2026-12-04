package com.example.bubblegun.preview;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * A small software rasterizer for the animation preview: textured or flat-coloured quads, a depth buffer,
 * see-through surfaces blended back to front, glowing layers added on top, simple directional shading. Enough to
 * judge motion; it does not try to match the game's lighting exactly.
 */
final class SoftRenderer {

    /** How a surface is drawn. */
    enum Material {
        /** Solid; texels with almost no alpha are cut out. */
        OPAQUE,
        /** See-through texels blend over what is behind; nearly solid texels are drawn as solid. */
        TRANSLUCENT,
        /** Added on top of what is visible (glowing eyes). */
        GLOW
    }

    /** A loaded texture. */
    record Texture(int[] argb, int width, int height) {

        /**
         * Reads a PNG.
         *
         * @throws IOException if the file cannot be read or is not an image
         */
        static Texture load(Path path) throws IOException {
            BufferedImage image = ImageIO.read(path.toFile());
            if (image == null) {
                throw new IOException("Not an image: " + path);
            }
            int width = image.getWidth();
            int height = image.getHeight();
            return new Texture(image.getRGB(0, 0, width, height, null, 0, width), width, height);
        }

        int sample(double u, double v) {
            int x = Math.max(0, Math.min(width - 1, (int) Math.floor(u * width)));
            int y = Math.max(0, Math.min(height - 1, (int) Math.floor(v * height)));
            return argb[y * width + x];
        }
    }

    private record Vertex(double x, double y, double depth, double inverseW, double u, double v) {
    }

    private record Triangle(Vertex a, Vertex b, Vertex c, Texture texture, int color, Material material,
                            double shade, double nearness) {
    }

    private static final double SOLID_ALPHA = 0.98;
    private static final double CUTOUT_ALPHA = 0.1;
    private static final double MIN_ALPHA = 0.02;
    private static final double DEPTH_BIAS = 1.0e-4;
    private static final double NEAR_PLANE = 0.05;
    private static final double[] LIGHT = normalize(new double[] {0.35, 0.8, 0.5});

    private final int width;
    private final int height;
    private final List<Triangle> triangles = new ArrayList<>();
    private Mat4 view = Mat4.identity();
    private boolean perspective;
    private double pixelsPerUnit;

    SoftRenderer(int width, int height) {
        this.width = width;
        this.height = height;
    }

    /** Orthographic camera: world points go through the view transform and are scaled to pixels. */
    void orthographic(Mat4 viewTransform, double pixelsPerBlock) {
        this.view = viewTransform.copy();
        this.perspective = false;
        this.pixelsPerUnit = pixelsPerBlock;
    }

    /** Perspective camera at the view-space origin looking down -z, with a vertical field of view. */
    void perspective(Mat4 viewTransform, double fovDegrees) {
        this.view = viewTransform.copy();
        this.perspective = true;
        this.pixelsPerUnit = height / 2.0 / Math.tan(Math.toRadians(fovDegrees) / 2.0);
    }

    /**
     * Adds a quad.
     *
     * @param corners four world points, in order around the quad
     * @param uvs     texture coordinates 0..1 of the corners, or {@code null} for a flat colour
     * @param texture texture, or {@code null} for a flat colour
     * @param color   flat colour (ARGB) when there is no texture
     */
    void quad(double[][] corners, double[][] uvs, Texture texture, int color, Material material) {
        double[][] viewPoints = new double[4][];
        for (int i = 0; i < 4; i++) {
            viewPoints[i] = view.apply(corners[i][0], corners[i][1], corners[i][2]);
            if (perspective && viewPoints[i][2] > -NEAR_PLANE) {
                return;
            }
        }
        double shade = shade(viewPoints);
        Vertex[] vertices = new Vertex[4];
        for (int i = 0; i < 4; i++) {
            double u = uvs == null ? 0.0 : uvs[i][0];
            double v = uvs == null ? 0.0 : uvs[i][1];
            vertices[i] = project(viewPoints[i], u, v);
        }
        addTriangle(vertices[0], vertices[1], vertices[2], texture, color, material, shade);
        addTriangle(vertices[0], vertices[2], vertices[3], texture, color, material, shade);
    }

    /** Draws everything added so far over a vertical gradient, then forgets the geometry. */
    BufferedImage render(int backgroundTop, int backgroundBottom) {
        int[] pixels = new int[width * height];
        double[] depth = new double[width * height];
        for (int y = 0; y < height; y++) {
            int row = lerpColor(backgroundTop, backgroundBottom, y / (double) Math.max(1, height - 1));
            for (int x = 0; x < width; x++) {
                pixels[y * width + x] = row;
                depth[y * width + x] = Double.NEGATIVE_INFINITY;
            }
        }
        for (Triangle triangle : triangles) {
            if (triangle.material() != Material.GLOW) {
                rasterize(triangle, pixels, depth, Pass.SOLID);
            }
        }
        List<Triangle> blended = new ArrayList<>();
        for (Triangle triangle : triangles) {
            if (triangle.material() == Material.TRANSLUCENT) {
                blended.add(triangle);
            }
        }
        blended.sort(Comparator.comparingDouble(Triangle::nearness));
        for (Triangle triangle : blended) {
            rasterize(triangle, pixels, depth, Pass.BLEND);
        }
        for (Triangle triangle : triangles) {
            if (triangle.material() == Material.GLOW) {
                rasterize(triangle, pixels, depth, Pass.GLOW);
            }
        }
        triangles.clear();
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        image.setRGB(0, 0, width, height, pixels, 0, width);
        return image;
    }

    /** Screen position of a world point, or {@code null} if it is behind a perspective camera. */
    double[] toScreen(double x, double y, double z) {
        double[] point = view.apply(x, y, z);
        if (perspective && point[2] > -NEAR_PLANE) {
            return null;
        }
        Vertex vertex = project(point, 0.0, 0.0);
        return new double[] {vertex.x(), vertex.y()};
    }

    private enum Pass { SOLID, BLEND, GLOW }

    private Vertex project(double[] point, double u, double v) {
        if (perspective) {
            double distance = -point[2];
            return new Vertex(width / 2.0 + point[0] / distance * pixelsPerUnit,
                    height / 2.0 - point[1] / distance * pixelsPerUnit, 1.0 / distance, 1.0 / distance, u, v);
        }
        return new Vertex(width / 2.0 + point[0] * pixelsPerUnit, height / 2.0 - point[1] * pixelsPerUnit,
                point[2], 1.0, u, v);
    }

    private void addTriangle(Vertex a, Vertex b, Vertex c, Texture texture, int color, Material material,
                             double shade) {
        double nearness = (a.depth() + b.depth() + c.depth()) / 3.0;
        triangles.add(new Triangle(a, b, c, texture, color, material, shade, nearness));
    }

    private void rasterize(Triangle triangle, int[] pixels, double[] depthBuffer, Pass pass) {
        Vertex a = triangle.a();
        Vertex b = triangle.b();
        Vertex c = triangle.c();
        double area = edge(a, b, c.x(), c.y());
        if (Math.abs(area) < 1.0e-9) {
            return;
        }
        int minX = Math.max(0, (int) Math.floor(Math.min(a.x(), Math.min(b.x(), c.x()))));
        int maxX = Math.min(width - 1, (int) Math.ceil(Math.max(a.x(), Math.max(b.x(), c.x()))));
        int minY = Math.max(0, (int) Math.floor(Math.min(a.y(), Math.min(b.y(), c.y()))));
        int maxY = Math.min(height - 1, (int) Math.ceil(Math.max(a.y(), Math.max(b.y(), c.y()))));
        for (int y = minY; y <= maxY; y++) {
            for (int x = minX; x <= maxX; x++) {
                double px = x + 0.5;
                double py = y + 0.5;
                double w0 = edge(b, c, px, py) / area;
                double w1 = edge(c, a, px, py) / area;
                double w2 = 1.0 - w0 - w1;
                if (w0 < 0.0 || w1 < 0.0 || w2 < 0.0) {
                    continue;
                }
                int index = y * width + x;
                double depth = w0 * a.depth() + w1 * b.depth() + w2 * c.depth();
                if (depth < depthBuffer[index] - DEPTH_BIAS) {
                    continue;
                }
                int texel = texel(triangle, w0, w1, w2);
                double alpha = (texel >>> 24) / 255.0;
                shadePixel(triangle, pass, texel, alpha, depth, index, pixels, depthBuffer);
            }
        }
    }

    private void shadePixel(Triangle triangle, Pass pass, int texel, double alpha, double depth, int index,
                            int[] pixels, double[] depthBuffer) {
        switch (pass) {
            case SOLID -> {
                double threshold = triangle.material() == Material.OPAQUE ? CUTOUT_ALPHA : SOLID_ALPHA;
                if (alpha >= threshold) {
                    pixels[index] = scale(texel, triangle.shade());
                    depthBuffer[index] = depth;
                }
            }
            case BLEND -> {
                if (alpha > MIN_ALPHA && alpha < SOLID_ALPHA) {
                    pixels[index] = lerpColor(pixels[index], scale(texel, triangle.shade()), alpha);
                }
            }
            case GLOW -> {
                if (alpha > MIN_ALPHA) {
                    pixels[index] = add(pixels[index], texel, alpha);
                }
            }
        }
    }

    private static int texel(Triangle triangle, double w0, double w1, double w2) {
        if (triangle.texture() == null) {
            return triangle.color();
        }
        Vertex a = triangle.a();
        Vertex b = triangle.b();
        Vertex c = triangle.c();
        double inverseW = w0 * a.inverseW() + w1 * b.inverseW() + w2 * c.inverseW();
        double u = (w0 * a.u() * a.inverseW() + w1 * b.u() * b.inverseW() + w2 * c.u() * c.inverseW()) / inverseW;
        double v = (w0 * a.v() * a.inverseW() + w1 * b.v() * b.inverseW() + w2 * c.v() * c.inverseW()) / inverseW;
        return triangle.texture().sample(u, v);
    }

    private static double edge(Vertex from, Vertex to, double x, double y) {
        return (to.x() - from.x()) * (y - from.y()) - (to.y() - from.y()) * (x - from.x());
    }

    private static double shade(double[][] points) {
        double[] first = subtract(points[1], points[0]);
        double[] second = subtract(points[3], points[0]);
        double[] normal = normalize(new double[] {
                first[1] * second[2] - first[2] * second[1],
                first[2] * second[0] - first[0] * second[2],
                first[0] * second[1] - first[1] * second[0],
        });
        double facing = Math.abs(normal[0] * LIGHT[0] + normal[1] * LIGHT[1] + normal[2] * LIGHT[2]);
        return 0.55 + 0.45 * facing;
    }

    private static double[] subtract(double[] a, double[] b) {
        return new double[] {a[0] - b[0], a[1] - b[1], a[2] - b[2]};
    }

    private static double[] normalize(double[] vector) {
        double length = Math.sqrt(vector[0] * vector[0] + vector[1] * vector[1] + vector[2] * vector[2]);
        if (length < 1.0e-12) {
            return new double[] {0.0, 0.0, 1.0};
        }
        return new double[] {vector[0] / length, vector[1] / length, vector[2] / length};
    }

    private static int scale(int color, double factor) {
        int r = (int) Math.min(255, ((color >> 16) & 0xFF) * factor);
        int g = (int) Math.min(255, ((color >> 8) & 0xFF) * factor);
        int b = (int) Math.min(255, (color & 0xFF) * factor);
        return (r << 16) | (g << 8) | b;
    }

    private static int add(int base, int glow, double alpha) {
        int r = (int) Math.min(255, ((base >> 16) & 0xFF) + ((glow >> 16) & 0xFF) * alpha);
        int g = (int) Math.min(255, ((base >> 8) & 0xFF) + ((glow >> 8) & 0xFF) * alpha);
        int b = (int) Math.min(255, (base & 0xFF) + (glow & 0xFF) * alpha);
        return (r << 16) | (g << 8) | b;
    }

    static int lerpColor(int from, int to, double amount) {
        int r = (int) Math.round(((from >> 16) & 0xFF) + (((to >> 16) & 0xFF) - ((from >> 16) & 0xFF)) * amount);
        int g = (int) Math.round(((from >> 8) & 0xFF) + (((to >> 8) & 0xFF) - ((from >> 8) & 0xFF)) * amount);
        int b = (int) Math.round((from & 0xFF) + ((to & 0xFF) - (from & 0xFF)) * amount);
        return (r << 16) | (g << 8) | b;
    }
}
