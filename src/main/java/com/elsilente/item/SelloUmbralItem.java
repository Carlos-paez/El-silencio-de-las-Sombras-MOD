package com.elsilente.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.List;

/**
 * SELLO DEL UMBRAL (§17 de MEJORAS.md): artefacto final del reino.
 *
 * Se obtiene al derrotar a Los DOS jefes del reino (El Celador y La Madre de
 * Cenizas). Es un talisman pasivo: mientras lo llevas en el inventario emana
 * un vigor antiguo que protege a su portador. Cada pocos segundos aplica un
 * breve pulso de fuerza y resistencia, y su brillo disipa la oscuridad.
 *
 * No abre ningun portal (ese papel es del Umbral): es la recompensa pura de
 * explorar y dominar el reino de las sombras.
 */
public class SelloUmbralItem extends Item {

    /** Pulso de vigor cada cuantos ticks (~5 s). */
    private static final int PULSE_INTERVAL = 100;

    public SelloUmbralItem(Properties properties) {
        super(properties);
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        super.inventoryTick(stack, level, entity, slot, selected);
        if (level.isClientSide || !(entity instanceof Player player)) {
            return;
        }
        if (player.tickCount % PULSE_INTERVAL != 0) {
            return;
        }
        // Pulso de vigor: fuerza y resistencia breves.
        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 120, 0, true, true, true));
        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 120, 0, true, true, true));
        // La oscuridad no prende en quien porta el Sello.
        if (player.hasEffect(MobEffects.DARKNESS)) {
            player.removeEffect(MobEffects.DARKNESS);
        }
        if (level.random.nextFloat() < 0.25F) {
            level.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME,
                    SoundSource.PLAYERS, 0.3F, 0.6F);
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("elsilente.tooltip.sello")
                .withStyle(ChatFormatting.GOLD, ChatFormatting.ITALIC));
        tooltip.add(Component.translatable("elsilente.tooltip.sello.hint")
                .withStyle(ChatFormatting.DARK_GRAY));
    }
}
