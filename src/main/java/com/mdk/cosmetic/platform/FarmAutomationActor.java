package com.mdk.cosmetic.platform;

import com.mojang.authlib.GameProfile;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/** Detached player identity for claim-protection events when the farm owner is offline. */
public final class FarmAutomationActor {
    private FarmAutomationActor() {}

    public static ServerPlayer get(ServerLevel level, GameProfile owner) {
        return new ServerPlayer(level.getServer(), level, owner, ClientInformation.createDefault());
    }
}
