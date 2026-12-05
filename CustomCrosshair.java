/*
 * Custom Crosshair (mira redonda configuravel) para Minecraft 26.2 (Fabric)
 *
 * Port da logica do modulo "Custom Crosshair" do SoberClient Free
 * Copyright (C) 2026 Violet, GPL-3.0-only.
 * Obra derivada: se voce distribuir este mod/cliente, ele precisa ser
 * GPL-3.0 com o codigo-fonte disponivel, mantendo este aviso.
 *
 * Reconstruido a partir do bytecode (sem o fonte original).
 */
package crosshair;

import com.mojang.blaze3d.platform.NativeImage;                      // MC-API
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;                               // MC-API
import net.minecraft.client.gui.GuiGraphicsExtractor;                       // MC-API
import net.minecraft.client.renderer.RenderPipelines;                // MC-API
import net.minecraft.client.renderer.texture.DynamicTexture;         // MC-API
import net.minecraft.resources.Identifier;                           // MC-API (antes ResourceLocation)
import net.minecraft.world.phys.Vec3;                                // MC-API
import org.joml.Matrix3x2fStack;

public final class CustomCrosshair {

    public enum Shape { RING, DOT, CROSS, HIT }

    // ---- configuracoes (mesmos nomes, faixas e padroes do SoberClient) ----
    public static boolean enabled = true;
    public static Shape shape = Shape.RING;
    public static int color = 0xFF5FE3EE;      // ARGB (tema = sua cor de destaque)
    public static int size = 9;                // 3..30
    public static int thickness = 2;           // 1..6
    public static int gap = 3;                 // 0..15
    public static int opacity = 100;           // 20..100 (%)
    public static boolean outline = true;      // borda escura fina
    public static boolean glow = true;         // brilho suave na cor da mira
    public static boolean dynamic = false;     // abre ao andar/atacar
    public static boolean hitAnimation = true; // pulso + X ao acertar

    // ---- estado ----
    private static float spread;
    private static float lastCooldown;
    private static long hitAt;
    private static long lastFrame = System.nanoTime();

    private CustomCrosshair() {}

    /** Chame a cada tick do cliente. Detecta o acerto (para a animacao de hit). */
    public static void onTick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            float cooldown = mc.player.getAttackStrengthScale(0.0f);
            if (lastCooldown > 0.85f && cooldown < 0.3f && mc.crosshairPickEntity != null) {
                hitAt = System.currentTimeMillis();
            }
            lastCooldown = cooldown;
        }
    }

    /** Desenha a mira. Retorna true se desenhou (entao pule a mira vanilla). */
    public static boolean render(GuiGraphicsExtractor g) {
        Minecraft mc = Minecraft.getInstance();
        if (!enabled || mc.player == null) return false;

        long nowNs = System.nanoTime();
        float dt = Math.min(0.1f, (nowNs - lastFrame) / 1.0E9f);
        lastFrame = nowNs;

        float cooldown = mc.player.getAttackStrengthScale(mc.getDeltaTracker().getGameTimeDeltaPartialTick(true));

        float target = 0.0f;
        if (dynamic) {
            Vec3 v = mc.player.getDeltaMovement();
            double speed = Math.hypot(v.x, v.z) * 20.0;
            target += (float) Math.min(4.0, speed * 0.6);
            target += (1.0f - cooldown) * 4.0f;
            if (!mc.player.onGround()) target += 2.0f;
        }
        spread += (target - spread) * (1.0f - (float) Math.exp(-dt * 14.0f));

        float alpha = opacity / 100.0f;
        long now = System.currentTimeMillis();
        long hitAge = now - hitAt;

        int drawSize = size;
        if (hitAnimation && hitAge < 220) {
            float p = 1.0f - hitAge / 220.0f;
            drawSize = Math.round(size * (1.0f + 0.35f * p * p));
        }

        draw(g, shape, drawSize, thickness, gap + Math.round(spread), outline, glow, color, alpha);

        if (hitAnimation && hitAge < 300) {
            float p = hitAge / 300.0f;
            float e = 1.0f - (1.0f - p) * (1.0f - p) * (1.0f - p);
            draw(g, Shape.HIT, size + 3 + Math.round(e * 7.0f), Math.max(1, thickness), 0,
                    outline, false, -1, alpha * (1.0f - p));
        }
        return true;
    }

    // =====================================================================
    //  Renderizador: mascara (preenchimento, contorno, brilho) em textura
    // =====================================================================

    private record Mask(Identifier fill, Identifier outline, Identifier glow, int size) {}

    private static final Map<String, Mask> CACHE = new LinkedHashMap<>();
    private static int counter;

    private static void draw(GuiGraphicsExtractor g, Shape s, int size, int thickness, int gap,
                             boolean outline, boolean glow, int color, float alpha) {
        Minecraft mc = Minecraft.getInstance();
        int fbW = mc.getWindow().getWidth();
        int fbH = mc.getWindow().getHeight();
        float sx = fbW / (float) Math.max(1, g.guiWidth());
        float sy = fbH / (float) Math.max(1, g.guiHeight());

        String key = s + ":" + size + ":" + thickness + ":" + gap;
        Mask mask = CACHE.get(key);
        if (mask == null) {
            mask = create(s, size, thickness, gap);
            if (mask == null) return;
            CACHE.put(key, mask);
            if (CACHE.size() > 64) {                       // descarta a mais antiga
                Iterator<Map.Entry<String, Mask>> it = CACHE.entrySet().iterator();
                Mask old = it.next().getValue();
                it.remove();
                mc.getTextureManager().release(old.fill());
                mc.getTextureManager().release(old.outline());
                mc.getTextureManager().release(old.glow());
            }
        }

        int m = mask.size();
        int x0 = fbW / 2 - m / 2;
        int y0 = fbH / 2 - m / 2;

        Matrix3x2fStack pose = g.pose();
        pose.pushMatrix();
        pose.identity();
        pose.scale(1.0f / sx, 1.0f / sy);                 // desenha em pixels fisicos

        int a = Math.round(255.0f * Math.max(0.0f, Math.min(1.0f, alpha)));
        int fillColor = (Math.round((color >>> 24) / 255.0f * a) << 24) | (color & 0xFFFFFF);

        if (glow) {
            g.blit(RenderPipelines.GUI_TEXTURED, mask.glow(), x0, y0, 0.0f, 0.0f, m, m, m, m, m, m,
                    (Math.round(a * 0.55f) << 24) | (color & 0xFFFFFF));
        }
        if (outline) {
            g.blit(RenderPipelines.GUI_TEXTURED, mask.outline(), x0, y0, 0.0f, 0.0f, m, m, m, m, m, m,
                    Math.round(a * 0.8f) << 24);
        }
        g.blit(RenderPipelines.GUI_TEXTURED, mask.fill(), x0, y0, 0.0f, 0.0f, m, m, m, m, m, m, fillColor);

        pose.popMatrix();
    }

    private static Mask create(Shape s, int size, int thickness, int gap) {
        float extent = switch (s) {
            case DOT   -> 0.6f + size * 0.22f + thickness * 0.5f;
            case CROSS -> gap + size + thickness;
            case RING  -> size * 0.8f + gap * 0.5f + size * 0.12f + thickness;
            case HIT   -> size * 0.95f + thickness;
        };
        int pad = 7;
        int m = 2 * ((int) Math.ceil(extent) + pad) + 1;
        float[] cov = new float[m * m];
        float half = m / 2.0f;

        // supersampling 4x4 por pixel
        for (int py = 0; py < m; py++) {
            for (int px = 0; px < m; px++) {
                int inside = 0;
                for (int sy = 0; sy < 4; sy++) {
                    for (int sx = 0; sx < 4; sx++) {
                        float x = px + (sx + 0.5f) / 4.0f - half;
                        float y = py + (sy + 0.5f) / 4.0f - half;
                        if (distance(s, x, y, size, thickness, gap) <= 0.0f) inside++;
                    }
                }
                cov[py * m + px] = inside / 16.0f;
            }
        }

        float[] outlineMask = dilate(cov, m, 1.25f);
        float[] glowMask = blur(cov, m, 3);

        int id = counter++;
        Identifier fill = register("mask_" + id + "_fill", cov, m, 1.0f);
        Identifier out = register("mask_" + id + "_outline", outlineMask, m, 1.0f);
        Identifier glw = register("mask_" + id + "_glow", glowMask, m, 1.8f);
        return new Mask(fill, out, glw, m);
    }

    private static Identifier register(String name, float[] data, int m, float gain) {
        NativeImage img = new NativeImage(m, m, false);
        for (int i = 0; i < m * m; i++) {
            int v = Math.round(Math.max(0.0f, Math.min(1.0f, data[i] * gain)) * 255.0f);
            img.setPixel(i % m, i / m, (v << 24) | 0xFFFFFF);
        }
        Identifier id = Identifier.fromNamespaceAndPath("crosshair", name);
        Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(() -> name, img));
        return id;
    }

    // =====================================================================
    //  Formas (distancia com sinal: <= 0 e dentro da forma)
    // =====================================================================

    private static float distance(Shape s, float x, float y, int size, int thickness, int gap) {
        float d = (float) Math.sqrt(x * x + y * y);
        float halfT = thickness / 2.0f;
        float hw = Math.max(0.9f, thickness * 0.75f);

        switch (s) {
            case DOT:
                return d - (0.6f + size * 0.22f + thickness * 0.5f);
            case CROSS: {
                float best = Float.MAX_VALUE;
                for (int k = 0; k < 4; k++) {
                    best = Math.min(best, ray(x, y, k * Math.PI / 2.0, gap + halfT, gap + size + halfT, halfT));
                }
                return best;
            }
            case RING: {
                float r = size * 0.8f + gap * 0.5f;       // anel + ponto central
                return Math.min(Math.abs(d - r) - halfT, d - hw);
            }
            case HIT: {
                float best = Float.MAX_VALUE;             // X: 4 diagonais
                for (int k = 0; k < 4; k++) {
                    best = Math.min(best, ray(x, y, 0.7853981633974483 + k * Math.PI / 2.0,
                            size * 0.35f, size * 0.95f, halfT));
                }
                return best;
            }
        }
        return d;
    }

    private static float ray(float x, float y, double angle, float from, float to, float halfWidth) {
        float c = (float) Math.cos(angle);
        float sn = (float) Math.sin(angle);
        return capsule(x, y, c * from, sn * from, c * to, sn * to, halfWidth);
    }

    private static float capsule(float px, float py, float ax, float ay, float bx, float by, float radius) {
        float dx = bx - ax;
        float dy = by - ay;
        float t = Math.max(0.0f, Math.min(1.0f,
                ((px - ax) * dx + (py - ay) * dy) / Math.max(1.0E-6f, dx * dx + dy * dy)));
        float cx = ax + dx * t - px;
        float cy = ay + dy * t - py;
        return (float) Math.sqrt(cx * cx + cy * cy) - radius;
    }

    // =====================================================================
    //  Contorno (dilatacao) e brilho (blur de caixa, 2 passadas)
    // =====================================================================

    private static float[] dilate(float[] src, int m, float radius) {
        float[] out = new float[m * m];
        int r = (int) Math.ceil(radius);
        for (int y = 0; y < m; y++) {
            for (int x = 0; x < m; x++) {
                float best = 0.0f;
                for (int oy = -r; oy <= r; oy++) {
                    for (int ox = -r; ox <= r; ox++) {
                        int nx = x + ox;
                        int ny = y + oy;
                        if (nx < 0 || ny < 0 || nx >= m || ny >= m) continue;
                        float dist = (float) Math.sqrt(ox * ox + oy * oy);
                        float w = Math.max(0.0f, Math.min(1.0f, radius + 0.5f - dist));
                        best = Math.max(best, src[ny * m + nx] * w);
                    }
                }
                out[y * m + x] = best;
            }
        }
        return out;
    }

    private static float[] blur(float[] src, int m, int radius) {
        float[] cur = src.clone();
        float norm = 2 * radius + 1;
        for (int pass = 0; pass < 2; pass++) {
            float[] h = new float[m * m];
            for (int y = 0; y < m; y++) {
                for (int x = 0; x < m; x++) {
                    float sum = 0.0f;
                    for (int o = -radius; o <= radius; o++) {
                        sum += cur[y * m + Math.max(0, Math.min(m - 1, x + o))];
                    }
                    h[y * m + x] = sum / norm;
                }
            }
            float[] v = new float[m * m];
            for (int y = 0; y < m; y++) {
                for (int x = 0; x < m; x++) {
                    float sum = 0.0f;
                    for (int o = -radius; o <= radius; o++) {
                        sum += h[Math.max(0, Math.min(m - 1, y + o)) * m + x];
                    }
                    v[y * m + x] = sum / norm;
                }
            }
            cur = v;
        }
        return cur;
    }
}
