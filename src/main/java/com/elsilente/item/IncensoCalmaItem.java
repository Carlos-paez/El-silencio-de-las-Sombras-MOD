package com.elsilente.item;

import com.elsilente.ElSilenteMod;
import com.elsilente.event.IncenseHandler;
import com.elsilente.event.PresenceHandler;
import net.minecraft.ChatFormatting;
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
 * INCIENSO DE CALMA (defensa nueva): al encenderlo (clic derecho) envuelve al
 * jugador en un aroma de 30 s que lo calma a ojos del mundo de las sombras:
 * El Silente no inicia ni mantiene persecucion, las emboscadas se suspenden y
 * la presencia acumulada baja. Consumible.
 */
@Mod.EventBusSubscriber(modid = ElSilenteMod.MODID)
public class IncensoCalmaItem extends Item {

    /** Enfriamiento entre usos (ticks): evita encadenar auras. */
    private static final int COOLDOWN = 100;

    public IncensoCalmaItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!(level instanceof ServerLevel server)) {
            return InteractionResultHolder.success(stack);
        }

        IncenseHandler.calm(player);
        server.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, player.getX(), player.getY() + 1.4D,
                player.getZ(), 30, 0.5D, 0.6D, 0.5D, 0.01D);
        server.playSound(null, player.blockPosition(), SoundEvents.CANDLE_EXTINGUISH,
                SoundSource.PLAYERS, 0.7F, 0.8F);
        if (player instanceof ServerPlayer serverPlayer) {
            PresenceHandler.lower(serverPlayer, 15);
        }
        player.displayClientMessage(Component.translatable("elsilente.message.incense")
                .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC), true);

        player.getCooldowns().addCooldown(this, COOLDOWN);
        if (!player.getAbilities().instabuild) {
            stack.shrink(1);
        }
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("elsilente.tooltip.incienso")
                .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        tooltip.add(Component.translatable("elsilente.tooltip.incienso.hint")
                .withStyle(ChatFormatting.DARK_GRAY));
    }
}
