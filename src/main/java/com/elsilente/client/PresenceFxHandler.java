package com.elsilente.client;

import com.elsilente.ElSilenteMod;
import com.elsilente.config.ElSilenteConfig;
import com.elsilente.registry.ModSounds;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Efectos CLIENT de la presencia acumulativa (PresenceHandler sincroniza el
 * nivel via PresenceSyncPacket -> ClientPresence):
 *
 *  - Niebla dinámica (>= 30): la niebla se espresa hasta un 40% al maximo.
 *  - Alucinaciones (>= 40): susurros y humo falsos detras del jugador, sin
 *    entidad real (coste de servidor: cero). Cada alucinacion dispara un
 *    pulso de vignette.
 *  - Vignette (>= 60): oscurecimiento sutil de los bordes que crece con el
 *    nivel; cosmetico, no afecta a los controles.
 */
@Mod.EventBusSubscriber(modid = ElSilenteMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE,
        value = Dist.CLIENT)
public class PresenceFxHandler {

    /** Intensidad temporal (0..1) de la vignette tras una alucinacion. */
    private static float pulse = 0.0F;
    private static int tickCounter = 0;

    private PresenceFxHandler() {
    }

    // -------------------------------------------------------------------------
    // Alucinaciones: susurros y humo falsos en el cliente.
    // -------------------------------------------------------------------------

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.isPaused()) {
            return;
        }
        pulse *= 0.995F;
        if (++tickCounter % 10 != 0) {
            return;
        }

        int level = ClientPresence.getLevel();
        if (level < 40) {
            return;
        }
        // Probabilidad por cada 10 ticks: ~0.25% con presencia 40, ~1.5% con 100.
        float intensity = (float) ElSilenteConfig.COMMON.presenceHallucinationIntensity.get().doubleValue();
        if (intensity <= 0.0F) {
            return;
        }
        float chance = (0.0025F + (level - 40) / 60.0F * 0.0125F) * intensity;
        if (mc.player.getRandom().nextFloat() > chance) {
            return;
        }

        hallucinate(mc, level);
    }

    /** Materializa una sombra efimera detras del jugador (solo visual). */
    private static void hallucinate(Minecraft mc, int level) {
        Player player = mc.player;
        // Detras del jugador (yaw + 180, margen +-70 grados), a 6-14 bloques.
        float yaw = player.getYRot() + 180.0F + (player.getRandom().nextFloat() - 0.5F) * 140.0F;
        double rad = Math.toRadians(yaw);
        double dist = 6.0D + player.getRandom().nextDouble() * 8.0D;
        double x = player.getX() - Math.sin(rad) * dist;
        double z = player.getZ() + Math.cos(rad) * dist;
        double y = player.getY();

        if (!mc.level.hasChunkAt(player.blockPosition())) {
            return;
        }
        // Susurro posicional falso (solo lo oye este cliente).
        mc.level.playLocalSound(x, y + 1.0D, z, ModSounds.WHISPER.get(),
                SoundSource.HOSTILE, 0.6F, 0.8F + player.getRandom().nextFloat() * 0.4F, false);
        // Humo negro condensandose.
        for (int i = 0; i < 12; i++) {
            mc.level.addParticle(ParticleTypes.LARGE_SMOKE,
                    x + (player.getRandom().nextDouble() - 0.5D) * 0.6D,
                    y + player.getRandom().nextDouble() * 1.8D,
                    z + (player.getRandom().nextDouble() - 0.5D) * 0.6D,
                    0.0D, 0.02D, 0.0D);
        }
        // Pulso de vignette: la vision se nubla un instante.
        pulse = Math.min(1.0F, 0.4F + level / 200.0F);
    }

    // -------------------------------------------------------------------------
    // Niebla dinámica + color de niebla oscurecido.
    // -------------------------------------------------------------------------

    @SubscribeEvent
    public static void onRenderFog(ViewportEvent.RenderFog event) {
        float t = totalFogFactor();
        if (t <= 0.0F) {
            return;
        }
        // Hasta 40% mas de densidad (niebla mas cerca) al maximo de presencia.
        event.setFarPlaneDistance(event.getFarPlaneDistance() * (1.0F - 0.4F * t));
        event.setNearPlaneDistance(event.getNearPlaneDistance() * (1.0F - 0.2F * t));
    }

    @SubscribeEvent
    public static void onFogColor(ViewportEvent.ComputeFogColor event) {
        float t = totalFogFactor();
        if (t <= 0.0F) {
            return;
        }
        // El mundo se vuelve mas negro-azulado.
        event.setRed(event.getRed() * (1.0F - 0.55F * t));
        event.setGreen(event.getGreen() * (1.0F - 0.60F * t));
        event.setBlue(event.getBlue() * (1.0F - 0.35F * t));
    }

    /**
     * Intensidad total de niebla: presencia + el frame de niebla del overlay
     * de pesadilla (ClientNightmare), que la dispara un instante al despertar.
     */
    private static float totalFogFactor() {
        return Math.max(fogFactor(), ClientNightmare.intensity());
    }

    /** Factor 0..1 de intensidad de la niebla de presencia (solo Overworld). */
    private static float fogFactor() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.level.dimension() != Level.OVERWORLD) {
            return 0.0F;
        }
        int level = ClientPresence.getLevel();
        if (level < 30) {
            return 0.0F;
        }
        float t = (level - 30) / 70.0F;
        float intensity = (float) ElSilenteConfig.COMMON.presenceFogIntensity.get().doubleValue();
        return t * intensity;
    }

    // -------------------------------------------------------------------------
    // Vignette de oscuridad en los bordes de la pantalla.
    // -------------------------------------------------------------------------

    @Mod.EventBusSubscriber(modid = ElSilenteMod.MODID, bus = Mod.EventBusSubscriber.Bus.MOD,
            value = Dist.CLIENT)
    public static class ModBus {

        @SubscribeEvent
        public static void onRegisterOverlays(RegisterGuiOverlaysEvent event) {
            event.registerAboveAll("presence_vignette", ModBus::renderVignette);
            event.registerAboveAll("presence_meter", ModBus::renderMeter);
            event.registerAboveAll("nightmare_flash", ClientNightmare::render);
        }

        /**
         * Medidor sutil de presencia (§5.3 de REVISION.md): 10 marcas sobre la
         * barra rapida que se encienden de gris azulado a purpura y a rojo.
         * Solo aparece a partir de presencia 5 y late por encima de 80, para no
         * ensuciar la pantalla al principio de la partida.
         */
        private static void renderMeter(Gui gui, GuiGraphics graphics, float partialTick,
                                        int width, int height) {
            if (!ElSilenteConfig.COMMON.presenceHud.get()) {
                return;
            }
            int level = ClientPresence.getLevel();
            if (level < 5) {
                return;
            }
            int marks = 10;
            int lit = (int) Math.ceil(level * marks / (double) ClientPresence.MAX);
            int markWidth = 4;
            int gap = 2;
            int total = marks * markWidth + (marks - 1) * gap;
            int left = width / 2 - total / 2;
            int top = height - 48;
            int bottom = top + 2;

            // Latido lento al borde del maximo: el mundo esta a punto de romperse.
            float alpha = 1.0F;
            if (level >= 80) {
                float phase = (Util.getMillis() % 1600L) / 1600.0F;
                alpha = 0.65F + 0.35F * (float) Math.abs(Math.sin(phase * Math.PI));
            }

            for (int i = 0; i < marks; i++) {
                int x = left + i * (markWidth + gap);
                if (i < lit) {
                    float t = i / (float) (marks - 1);
                    int rgb = t < 0.5F
                            ? lerpColor(0x3A4356, 0x7A4FBF, t * 2.0F)
                            : lerpColor(0x7A4FBF, 0xC0392B, (t - 0.5F) * 2.0F);
                    int a = (int) (200.0F * alpha);
                    graphics.fill(x, top, x + markWidth, bottom, (a << 24) | rgb);
                } else {
                    // Marca apagada: solo un punto tenue de referencia.
                    graphics.fill(x, top, x + markWidth, bottom, 0x28202028);
                }
            }
        }

        /** Mezcla lineal entre dos colores RGB (sin alfa). */
        private static int lerpColor(int from, int to, float t) {
            int fr = (from >> 16) & 0xFF;
            int fg = (from >> 8) & 0xFF;
            int fb = from & 0xFF;
            int tr = (to >> 16) & 0xFF;
            int tg = (to >> 8) & 0xFF;
            int tb = to & 0xFF;
            int r = (int) (fr + (tr - fr) * t);
            int g = (int) (fg + (tg - fg) * t);
            int b = (int) (fb + (tb - fb) * t);
            return (r << 16) | (g << 8) | b;
        }

        private static void renderVignette(Gui gui, GuiGraphics graphics, float partialTick,
                                           int width, int height) {
            int level = ClientPresence.getLevel();
            float base = level >= 60 ? (level - 60) / 40.0F * 0.35F : 0.0F;
            float intensity = Math.max(base, pulse * 0.45F);
            if (intensity <= 0.01F) {
                return;
            }
            int alpha = (int) (255.0F * Math.min(1.0F, intensity));
            // Gradiente desde cada borde hacia dentro (mas oscuro en el borde).
            int steps = 10;
            int maxBand = Math.min(width, height) / 5;
            int step = Math.max(1, maxBand / steps);
            for (int i = 0; i < steps; i++) {
                int bandAlpha = alpha * (steps - i) / (steps * 2);
                if (bandAlpha <= 0) {
                    continue;
                }
                int color = (bandAlpha << 24); // negro con alfa variable
                int offset = i * step;
                int opposite = offset + step;
                graphics.fill(0, offset, width, opposite, color);
                graphics.fill(0, height - opposite, width, height - offset, color);
                graphics.fill(offset, 0, opposite, height, color);
                graphics.fill(width - opposite, 0, width - offset, height, color);
            }
        }
    }
}
