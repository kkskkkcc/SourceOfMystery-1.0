package com.sourceofmystery.hud;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;

import java.util.ArrayList;
import java.util.List;

/** Small cut stones with a raised table, bevels and a fixed upper-left light. */
final class FacetedHealthGem {
    private static final float SCALE = 7.5f / 32;
    private static final float[][] DIAMOND = {{16,0},{32,15},{16,32},{0,15}};
    private static final float[][] ONYX = {{7,0},{25,0},{32,7},{32,25},{25,32},{7,32},{0,25},{0,7}};
    private static final int[] AMBER_RIM = {0xFFFFC45C,0xFF9C3408,0xFFDE6510,0xFFFFE3A0};
    private static final int[] AMBER_TABLE = {0xFFFFB63A,0xFFE87813,0xFFFFA22A,0xFFFFEDB4};
    private static final int[] ONYX_RIM = {0xFF85879D,0xFF55566C,0xFF1E1D2D,0xFF0A0A12,
            0xFF08090E,0xFF242330,0xFF454557,0xFFB5B3C9};
    private static final int[] ONYX_TABLE = {0xFF363647,0xFF242432,0xFF0C0D15,0xFF090A10,
            0xFF111019,0xFF23212E,0xFF393849,0xFF59596E};
    private static final int[] GOLD_RIM = {0xFFFFEBA0,0xFFB66B12,0xFFEBA52B,0xFFFFFFD1,
            0xFFB66B12,0xFFD28E20,0xFFFFD46C,0xFFFFFFD1};
    private static final int[] GOLD_TABLE = {0xFFFFDE6D,0xFFEFB137,0xFFFFC84B,0xFFFFFFBA,
            0xFFEDB239,0xFFFFC84B,0xFFFFDF7A,0xFFFFF2AA};

    static void render(GuiGraphics graphics, float x, float y, float fill, boolean divine,
                       boolean absorption, float time, int index) {
        float[][] outline = divine ? ONYX : DIAMOND;
        float[][] body = inset(outline, .88f), table = inset(outline, divine ? .51f : .48f);
        polygon(graphics, x + .4f, y + .55f, outline, 0xA608080D, -1);
        layer(graphics, x, y, outline, body, table, false, divine, absorption, -1);
        if (fill <= 0) return;
        float cut = 32 * (1 - fill);
        layer(graphics, x, y, outline, body, table, true, divine, absorption, cut);
        // The narrow upper-left reflection makes the ridge read at normal HUD scale.
        polygon(graphics, x, y, divine ? new float[][]{{7,3},{15,3},{9,5}}
                : new float[][]{{10,8},{16,2},{16,5}}, absorption ? 0xFFFFFFDB : divine ? 0xFFE1DDF4 : 0xFFFFF8D6, cut);
        if (divine && !absorption) {
            float band = (time * .48f + index * 2.7f) % 70 - 12;
            List<float[]> streak = clipped(body, 0, 1, -cut);
            streak = clip(streak, 1, .55f, -band);
            streak = clip(streak, -1, -.55f, band + 5);
            polygon(graphics, x, y, streak, 0x7D9A83E5);
            streak = clip(streak, 1, .55f, -band - 3.5f);
            polygon(graphics, x, y, streak, 0x99CCBAFF);
        }
    }

    private static void layer(GuiGraphics graphics, float x, float y, float[][] outline,
                              float[][] body, float[][] table, boolean full, boolean divine, boolean absorption, float cut) {
        polygon(graphics, x, y, outline, full ? absorption ? 0xFF70491A : divine ? 0xFF12111B : 0xFF4A210B : 0xFF15151D, cut);
        int[] rim = absorption ? GOLD_RIM : divine ? ONYX_RIM : AMBER_RIM;
        int[] face = absorption ? GOLD_TABLE : divine ? ONYX_TABLE : AMBER_TABLE;
        for (int i = 0; i < body.length; i++) {
            int next = (i + 1) % body.length;
            int edgeColor = full ? rim[i] : i < 2 ? 0xFF4A4854 : 0xFF292730;
            int faceColor = full ? face[i] : i < 2 ? 0xFF27252F : 0xFF1C1B23;
            polygon(graphics, x, y, new float[][]{body[i],body[next],table[next],table[i]}, edgeColor, cut);
            polygon(graphics, x, y, new float[][]{table[i],table[next],{14,13}}, faceColor, cut);
        }
    }

    private static float[][] inset(float[][] points, float amount) {
        float[][] result = new float[points.length][2];
        for (int i = 0; i < points.length; i++) {
            result[i][0] = 16 + (points[i][0] - 16) * amount;
            result[i][1] = 16 + (points[i][1] - 16) * amount;
        }
        return result;
    }

    private static List<float[]> clipped(float[][] points, float a, float b, float c) {
        return clip(new ArrayList<>(List.of(points)), a, b, c);
    }

    /** Clip the actual facets, keeping both the fill line and glint inside the stone. */
    private static List<float[]> clip(List<float[]> input, float a, float b, float c) {
        List<float[]> output = new ArrayList<>();
        if (input.isEmpty()) return output;
        float[] previous = input.get(input.size() - 1);
        float before = a * previous[0] + b * previous[1] + c;
        for (float[] point : input) {
            float after = a * point[0] + b * point[1] + c;
            if ((after >= 0) != (before >= 0)) {
                float t = before / (before - after);
                output.add(new float[]{previous[0] + (point[0] - previous[0]) * t,
                        previous[1] + (point[1] - previous[1]) * t});
            }
            if (after >= 0) output.add(point);
            previous = point; before = after;
        }
        return output;
    }

    private static void polygon(GuiGraphics graphics, float x, float y, float[][] points, int color, float cut) {
        polygon(graphics, x, y, clipped(points, 0, 1, -cut), color);
    }

    private static void polygon(GuiGraphics graphics, float x, float y, List<float[]> points, int color) {
        if (points.size() < 3) return;
        VertexConsumer vertices = graphics.bufferSource().getBuffer(RenderType.gui());
        for (int i = 1; i + 1 < points.size(); i++) {
            vertex(graphics, vertices, x, y, points.get(0), color);
            vertex(graphics, vertices, x, y, points.get(i + 1), color);
            vertex(graphics, vertices, x, y, points.get(i), color);
            vertex(graphics, vertices, x, y, points.get(i), color);
        }
    }

    private static void vertex(GuiGraphics graphics, VertexConsumer vertices, float x, float y, float[] point, int color) {
        vertices.vertex(graphics.pose().last().pose(), x + point[0] * SCALE, y + point[1] * SCALE, 0)
                .color(color >> 16 & 255, color >> 8 & 255, color & 255, color >>> 24).endVertex();
    }
}
