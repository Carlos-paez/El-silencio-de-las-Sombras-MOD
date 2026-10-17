package com.elsilente.event;

import com.elsilente.ElSilenteMod;
import com.elsilente.config.ElSilenteConfig;
import com.elsilente.entity.ElSilenteEntity;
import com.elsilente.util.Spawns;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Cuando El Silente mata a un jugador, le roba UN objeto (con peso x3 para
 * herramientas, armas y armaduras) y lo esconde en un cofre cercano.
 */
@Mod.EventBusSubscriber(modid = ElSilenteMod.MODID)
public class TheftHandler {

    /**
     * Cofres del Silente sin abrir por jugador (posiciones). El Amuleto del
     * Latido late hacia el botin robado mientras este mapa tenga una entrada
     * valida (se limpia al abrir el cofre). Es estado de sesion: tras un
     * reinicio el rastro se pierde pero el cofre sigue llamandose
     * "Cofre del Silente".
     *
     * Se guardan TODOS los cofres pendientes porque una Noche de Cosecha roba
     * dos objetos (antes el segundo botin borraba el rastro del primero).
     *
     * El cofre en si NO se borra si nadie lo abre: el botin sigue dentro y el
     * jugador puede volver a por el cuando quiera. Lo unico que se pierde al
     * reiniciar o cerrar sesion es el rastro del Amuleto.
     */
    private static final Map<UUID, List<BlockPos>> STOLEN_CHESTS = new HashMap<>();

    /**
     * Cofre del Silente pendiente mas cercano al jugador, o {@code null} si no
     * hay botin por recuperar (o si todos sus cofres estan en chunks sin cargar).
     */
    public static BlockPos getStolenChest(Player player) {
        List<BlockPos> pending = STOLEN_CHESTS.get(player.getUUID());
        if (pending == null || pending.isEmpty()) {
            return null;
        }
        BlockPos best = null;
        double bestDist = Double.MAX_VALUE;
        for (BlockPos pos : pending) {
            if (!player.level().isLoaded(pos)) {
                continue;
            }
            double dist = player.distanceToSqr(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D);
            if (dist < bestDist) {
                bestDist = dist;
                best = pos;
            }
        }
        return best;
    }

    /** Corta el rastro del botin de un jugador al cerrar sesion. */
    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        STOLEN_CHESTS.remove(event.getEntity().getUUID());
    }

    /** Vacia el rastro de botines al parar el servidor. */
    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        STOLEN_CHESTS.clear();
    }

    /*     * Al abrir el cofre se recupera el botin y se corta el rastro. */
    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.getEntity().level().isClientSide) {
            return;
        }
        List<BlockPos> pending = STOLEN_CHESTS.get(event.getEntity().getUUID());
        if (pending == null || !pending.remove(event.getPos())) {
            return;
        }
        if (pending.isEmpty()) {
            STOLEN_CHESTS.remove(event.getEntity().getUUID());
        }
        // «Recupera el botín» (§9): recuperaste lo que El Silente te robó.
        if (event.getEntity() instanceof ServerPlayer player) {
            AdvancementHandler.award(player, AdvancementHandler.RECUPERA_BOTIN, "recuperado");
        }
    }

    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event) {
        if (event.getEntity().level().isClientSide) {
            return;
        }
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }
        if (!(event.getSource().getEntity() instanceof ElSilenteEntity)) {
            return;
        }
        // El Silente te ha cazado: su rencor (nemesis) sube.
        NemesisHandler.raise(player, 15);
        if (!ElSilenteConfig.COMMON.theftEnabled.get()) {
            return;
        }

        ServerLevel level = (ServerLevel) player.level();
        // Sin duplicado con el drop por muerte: Forge lanza LivingDeathEvent
        // ANTES de dropAllDeathLoot, y stealOne vacia el slot del inventario
        // antes de que el jugador suelte el botin, asi que el objeto robado no
        // se cae al suelo (§4.7 de REVISION.md).
        // En una Noche de Cosecha El Silente cobra con hambre: roba DOS objetos.
        int steals = NightEventsHandler.current(level) == NightEventsHandler.Night.COSECHA ? 2 : 1;
        for (int i = 0; i < steals; i++) {
            if (!stealOne(player, level)) {
                break;
            }
        }
    }

    /** Intenta robar un objeto del inventario y esconderlo. @return true si robo algo. */
    private static boolean stealOne(Player player, ServerLevel level) {
        Inventory inventory = player.getInventory();

        List<ItemStack> candidates = new ArrayList<>();
        List<Integer> kinds = new ArrayList<>();
        List<Integer> indices = new ArrayList<>();
        collect(inventory.items, 0, candidates, kinds, indices);
        collect(inventory.armor, 1, candidates, kinds, indices);
        collect(inventory.offhand, 2, candidates, kinds, indices);

        if (candidates.isEmpty()) {
            return false;
        }

        int total = 0;
        int[] weights = new int[candidates.size()];
        for (int i = 0; i < candidates.size(); i++) {
            weights[i] = candidates.get(i).isDamageableItem() ? 3 : 1;
            total += weights[i];
        }
        int roll = player.getRandom().nextInt(total);
        int chosen = 0;
        for (int i = 0; i < weights.length; i++) {
            roll -= weights[i];
            if (roll < 0) {
                chosen = i;
                break;
            }
        }

        BlockPos spot = Spawns.findChestSpot(level, player.blockPosition(), 20, 40);
        if (spot == null || !level.getBlockState(spot).isAir() || !level.getBlockState(spot.above()).isAir()) {
            // Sin hueco valido no se roba: nunca se coloca un cofre sobre agua,
            // granja ni un bloque solido (§4.7 de REVISION.md).
            return false;
        }

        ItemStack stolen = candidates.get(chosen).copy();
        clearSlot(inventory, kinds.get(chosen), indices.get(chosen));

        level.setBlock(spot, Blocks.CHEST.defaultBlockState(), 3);
        if (level.getBlockEntity(spot) instanceof ChestBlockEntity chest) {
            chest.setItem(0, stolen);
            chest.setCustomName(Component.translatable("elsilente.chest.silente"));
            chest.setChanged();
        }

        STOLEN_CHESTS.computeIfAbsent(player.getUUID(), id -> new ArrayList<>()).add(spot);

        player.sendSystemMessage(Component.translatable("elsilente.message.theft.stolen")
                .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
        player.sendSystemMessage(Component.translatable("elsilente.message.theft.trail")
                .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
        return true;
    }

    private static void collect(List<ItemStack> source, int kind, List<ItemStack> candidates,
                                List<Integer> kinds, List<Integer> indices) {
        for (int i = 0; i < source.size(); i++) {
            if (!source.get(i).isEmpty()) {
                candidates.add(source.get(i));
                kinds.add(kind);
                indices.add(i);
            }
        }
    }

    private static void clearSlot(Inventory inventory, int kind, int index) {
        switch (kind) {
            case 0 -> inventory.items.set(index, ItemStack.EMPTY);
            case 1 -> inventory.armor.set(index, ItemStack.EMPTY);
            case 2 -> inventory.offhand.set(index, ItemStack.EMPTY);
            default -> {
            }
        }
    }
}
