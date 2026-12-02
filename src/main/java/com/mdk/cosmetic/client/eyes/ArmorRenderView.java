package com.mdk.cosmetic.client.eyes;



import net.minecraft.client.player.AbstractClientPlayer;

import net.minecraft.world.entity.EquipmentSlot;

import net.minecraft.world.entity.player.Player;

import net.minecraft.world.item.ItemStack;

import net.minecraft.world.item.Items;

import net.minecraft.tags.ItemTags;



import java.util.AbstractList;

import java.util.List;



/** A view of equipped armor for this player's current render call. Never writes to an inventory. */

public final class ArmorRenderView {

    private static final ThreadLocal<AbstractClientPlayer> HIDDEN = new ThreadLocal<>();



    public static AbstractClientPlayer begin(AbstractClientPlayer actor) {

        var previous = HIDDEN.get();

        restore(BodyClient.hiddenArmor(actor) != 0 ? actor : null);

        return previous;

    }

    public static void restore(AbstractClientPlayer previous) {

        if (previous == null) HIDDEN.remove();

        else HIDDEN.set(previous);

    }

    public static boolean active(Player owner) {

        return owner instanceof AbstractClientPlayer && HIDDEN.get() == owner;

    }

    public static ItemStack visible(Player actor, int index, ItemStack worn) {

        if ((BodyClient.hiddenArmor(actor) & com.mdk.cosmetic.eyes.BodyNetwork.armorBit(index)) == 0 || worn.isEmpty()

                || worn.has(net.minecraft.core.component.DataComponents.GLIDER) || worn.is(ItemTags.SKULLS) || worn.is(Items.CARVED_PUMPKIN))

            return worn;

        return ItemStack.EMPTY;

    }

    public static Iterable<ItemStack> armorSlots(Player actor) {

        // Some mod layers iterate armor directly. Retain vanilla's feet-to-head order and slot count.

        return new AbstractList<>() {

            private final List<ItemStack> equipped = com.mdk.cosmetic.platform.ArmorSlots.of(actor);

            @Override public ItemStack get(int index) {

                var stack=equipped.get(index);

                return active(actor) ? visible(actor,index,stack) : stack;

            }

            @Override public int size() { return equipped.size(); }

        };

    }

    private ArmorRenderView() {}

}

