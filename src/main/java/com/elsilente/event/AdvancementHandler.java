package com.elsilente.event;

import com.elsilente.ElSilenteMod;
import com.elsilente.entity.CeladorEntity;
import com.elsilente.entity.MadreCenizasEntity;
import com.elsilente.registry.ModItems;
import net.minecraft.advancements.Advancement;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Advances de narrativa in-game (§9 de MEJORAS.md).
 *
 * Algunos advancements no pueden usar triggers de vanilla (recuperar el botin
 * o invocar al Umbral son hechos propios del mod), asi que se conceden por
 * codigo con criterios "minecraft:impossible" definidos en los JSON de
 * data/elsilente/advancements/.
 */
@Mod.EventBusSubscriber(modid = ElSilenteMod.MODID)
public final class AdvancementHandler {

    public static final String RECUPERA_BOTIN = "recupera_botin";
    public static final String INVOCA_UMBRAL = "invoca_umbral";
    public static final String SOBREVIVE = "sobrevive_emboscada";
    public static final String REY_SILENTE = "rey_silente";
    public static final String DERROTA_CELADOR = "derrota_celador";
    public static final String DERROTA_MADRE = "derrota_madre_cenizas";
    public static final String SELLO_UMBRAL = "sello_umbral";

    private AdvancementHandler() {
    }

    /** Concede un criterio de un advancement del mod si existe. */
    public static void award(ServerPlayer player, String path, String criterion) {
        Advancement advancement = player.serverLevel().getServer().getAdvancements()
                .getAdvancement(new ResourceLocation(ElSilenteMod.MODID, path));
        if (advancement != null) {
            player.getAdvancements().award(advancement, criterion);
        }
    }

    /** ¿Ya tiene el jugador un advancement completo? */
    private static boolean has(ServerPlayer player, String path) {
        Advancement advancement = player.serverLevel().getServer().getAdvancements()
                .getAdvancement(new ResourceLocation(ElSilenteMod.MODID, path));
        return advancement != null
                && player.getAdvancements().getOrStartProgress(advancement).isDone();
    }

    /**
     * «Sobrevive a una emboscada»: se concede al matar a El Silente o cuando
     * el encargo se desvanace con tu vida (la otra via esta en vanish()).
     *
     * Los jefes del reino (§17) conceden sus propios advances y, cuando el
     * jugador ha derrotado a LOS DOS, recibe el Sello del Umbral.
     */
    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event) {
        if (event.getEntity().level().isClientSide) {
            return;
        }
        if (!(event.getSource().getEntity() instanceof ServerPlayer player)) {
            return;
        }
        if (event.getEntity() instanceof com.elsilente.entity.ElSilenteEntity) {
            award(player, SOBREVIVE, "venciste");
            return;
        }
        if (event.getEntity() instanceof CeladorEntity) {
            award(player, DERROTA_CELADOR, "derrotado");
            grantSelloIfBothDefeated(player);
        } else if (event.getEntity() instanceof MadreCenizasEntity) {
            award(player, DERROTA_MADRE, "derrotado");
            grantSelloIfBothDefeated(player);
        }
    }

    /**
     * Artefacto final (D3): al derrotar a Los DOS jefes del reino, el jugador
     * recibe el Sello del Umbral. No abre ningun portal; es recompensa pura.
     * Idempotente gracias al advance sello_umbral.
     */
    private static void grantSelloIfBothDefeated(ServerPlayer player) {
        if (has(player, SELLO_UMBRAL)) {
            return;
        }
        if (!has(player, DERROTA_CELADOR) || !has(player, DERROTA_MADRE)) {
            return;
        }
        award(player, SELLO_UMBRAL, "otorgado");
        ItemStack sello = new ItemStack(ModItems.SELLO_UMBRAL.get());
        if (!player.getInventory().add(sello)) {
            player.drop(sello, false);
        }
        player.level().playSound(null, player.blockPosition(),
                SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 1.0F, 0.7F);
        ElSilenteMod.LOGGER.info("[El Silente] {} ha derrotado a ambos jefes del reino: recibe el Sello del Umbral",
                player.getGameProfile().getName());
    }
}
