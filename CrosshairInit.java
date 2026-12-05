package crosshair;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.loader.api.FabricLoader;

/**
 * Liga a mira no jogo e le as configuracoes de config/customcrosshair.json.
 * Edite o arquivo com o jogo aberto: ele recarrega sozinho em ~1 segundo.
 */
public class CrosshairInit implements ClientModInitializer {

    /** Campos do arquivo de configuracao (mesmos nomes e faixas do SoberClient). */
    static class Config {
        boolean enabled = true;
        String shape = "RING";      // RING, DOT, CROSS
        String color = "#5FE3EE";   // cor da mira em hexadecimal
        int size = 9;               // 3..30
        int thickness = 2;          // 1..6
        int gap = 3;                // 0..15
        int opacity = 100;          // 20..100
        boolean outline = true;
        boolean glow = true;
        boolean dynamic = false;
        boolean hitAnimation = true;
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static Path file;
    private static long lastModified = -1;
    private static int ticks;

    @Override
    public void onInitializeClient() {
        file = FabricLoader.getInstance().getConfigDir().resolve("customcrosshair.json");
        reload(true);

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            CustomCrosshair.onTick();
            if (++ticks % 20 == 0) reload(false);
        });

        // Troca a mira vanilla pela personalizada.
        HudElementRegistry.replaceElement(VanillaHudElements.CROSSHAIR,
                original -> (graphics, delta) -> CustomCrosshair.render(graphics));
    }

    private static void reload(boolean first) {
        try {
            if (!Files.exists(file)) {
                Files.writeString(file, GSON.toJson(new Config()));
            }
            long mod = Files.getLastModifiedTime(file).toMillis();
            if (!first && mod == lastModified) return;
            lastModified = mod;

            Config c = GSON.fromJson(Files.readString(file), Config.class);
            if (c == null) return;
            CustomCrosshair.enabled = c.enabled;
            try {
                CustomCrosshair.shape = CustomCrosshair.Shape.valueOf(c.shape.toUpperCase());
            } catch (IllegalArgumentException ignored) {
                CustomCrosshair.shape = CustomCrosshair.Shape.RING;
            }
            CustomCrosshair.color = 0xFF000000 | Integer.parseInt(c.color.replace("#", ""), 16);
            CustomCrosshair.size = Math.max(3, Math.min(30, c.size));
            CustomCrosshair.thickness = Math.max(1, Math.min(6, c.thickness));
            CustomCrosshair.gap = Math.max(0, Math.min(15, c.gap));
            CustomCrosshair.opacity = Math.max(20, Math.min(100, c.opacity));
            CustomCrosshair.outline = c.outline;
            CustomCrosshair.glow = c.glow;
            CustomCrosshair.dynamic = c.dynamic;
            CustomCrosshair.hitAnimation = c.hitAnimation;
        } catch (IOException | RuntimeException ignored) {
            // arquivo invalido: mantem os valores anteriores
        }
    }
}
