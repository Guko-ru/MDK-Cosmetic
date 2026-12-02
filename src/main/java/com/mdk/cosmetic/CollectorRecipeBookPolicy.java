package com.mdk.cosmetic;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.fabricmc.loader.api.FabricLoader;

/** Reads the optional server recipe policy without changing the pack's configuration. */
final class CollectorRecipeBookPolicy {
    private enum Mode { INDIVIDUAL, DISABLED, SHARED }

    private record RecipeEssentials(Field config, Method current, Field disabled, Field showAll) {
        static RecipeEssentials bind() {
            try {
                Class<?> type = Class.forName("com.recipeessentials.config.CommonConfiguration");
                Field config = type.getField("config");
                return new RecipeEssentials(config, config.getType().getMethod("getCommonConfig"),
                        type.getField("disableRecipebook"), type.getField("recipebookShowAll"));
            } catch (ReflectiveOperationException | LinkageError | SecurityException ignored) {
                return null;
            }
        }

        Mode mode() {
            try {
                Object settings = current.invoke(config.get(null));
                if (settings == null) return null;
                if (disabled.getBoolean(settings)) return Mode.DISABLED;
                return showAll.getBoolean(settings) ? Mode.SHARED : Mode.INDIVIDUAL;
            } catch (ReflectiveOperationException | RuntimeException ignored) {
                // A different Recipe Essentials version can still use the vanilla persistence check.
                return null;
            }
        }
    }

    private static final class OptionalRecipeEssentials {
        static final RecipeEssentials API = RecipeEssentials.bind();
    }

    private CollectorRecipeBookPolicy() {}

    static Component restriction(ServerPlayer player) {
        if (!net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("recipeessentials")) return null;
        var api = OptionalRecipeEssentials.API;
        Mode mode = api == null ? null : api.mode();
        if (mode != null) return switch (mode) {
            case INDIVIDUAL -> null;
            case DISABLED -> CollectorAdminCatalog.text("recipe_book_disabled");
            case SHARED -> CollectorAdminCatalog.text("recipe_book_shared");
        };
        return player.getRecipeBook().pack().known().isEmpty()
                ? CollectorAdminCatalog.text("recipe_book_untracked") : null;
    }
}
