package com.elsilente.item;

import com.elsilente.ElSilenteMod;
import com.elsilente.event.ReinoHandler;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.List;

/**
 * BRUJULA DE CENIZA (exploracion del reino): un puntero de ceniza que siempre
 * recuerda donde quedo la Grieta de vuelta. Al usarla en el Reino de las
 * Sombras senala la direccion cardinal y la distancia al portal de retorno,
 * para que adentrarse en la ceniza no sea perderse para siempre.
 *
 * Fuera del reino no siente nada. No se gasta.
 */
@Mod.EventBusSubscriber(modid = ElSilenteMod.MODID)
public class CenizaCompassItem extends Item {

    /** Enfriamiento entre lecturas (ticks). */
    private static final int COOLDOWN = 20;

    private static final String[] CARDINALS = {
            "norte", "noreste", "este", "sureste", "sur", "suroeste", "oeste", "noroeste"
    };

    public CenizaCompassItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!(level instanceof ServerLevel server) || !(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResultHolder.success(stack);
        }

        if (!server.dimension().equals(ReinoHandler.REINO)) {
            serverPlayer.displayClientMessage(Component.translatable("elsilente.message.compass.elsewhere")
                    .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC), true);
            return InteractionResultHolder.fail(stack);
        }

        BlockPos portal = ReinoHandler.realmPortalPos(serverPlayer);
        if (portal == null) {
            serverPlayer.displayClientMessage(Component.translatable("elsilente.message.compass.lost")
                    .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC), true);
            return InteractionResultHolder.fail(stack);
        }

        double dx = portal.getX() + 0.5D - player.getX();
        double dz = portal.getZ() + 0.5D - player.getZ();
        int distance = (int) Math.round(Math.sqrt(dx * dx + dz * dz));
        if (distance <= 2) {
            serverPlayer.displayClientMessage(Component.translatable("elsilente.message.compass.here")
                    .withStyle(ChatFormatting.AQUA, ChatFormatting.ITALIC), true);
        } else {
            double angle = Math.toDegrees(Math.atan2(dx, -dz));
            int index = (int) Math.round(angle / 45.0D) & 7;
            String cardinal = CARDINALS[index];
            serverPlayer.displayClientMessage(Component.translatable("elsilente.message.compass.point",
                    cardinal, distance).withStyle(ChatFormatting.AQUA, ChatFormatting.ITALIC), true);
        }

        // Rastro de ceniza en la direccion del portal, para verlo en el mundo.
        double length = Math.max(1.0D, Math.sqrt(dx * dx + dz * dz));
        double ux = dx / length;
        double uz = dz / length;
        for (int i = 1; i <= 4; i++) {
            server.sendParticles(ParticleTypes.END_ROD,
                    player.getX() + ux * i, player.getY() + 1.0D, player.getZ() + uz * i,
                    3, 0.05D, 0.05D, 0.05D, 0.0D);
        }
        server.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME,
                SoundSource.PLAYERS, 0.5F, 1.6F);
        player.getCooldowns().addCooldown(this, COOLDOWN);
        return InteractionResultHolder.success(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("elsilente.tooltip.brujula")
                .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        tooltip.add(Component.translatable("elsilente.tooltip.brujula.hint")
                .withStyle(ChatFormatting.DARK_GRAY));
    }
}
