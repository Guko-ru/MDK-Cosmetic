package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.CollectorEffectsCatalog;
import com.mdk.cosmetic.CollectorStyleNetwork;
import com.mdk.cosmetic.MDKCosmetic;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static com.mdk.cosmetic.gametest.AutomationGameTests.check;

@GameTestHolder("mdkcosmetic_validation")
@PrefixGameTestTemplate(false)
public final class CollectorEffectGameTests {
    @GameTest(template="automation_empty")
    public static void catalogueUsesDistinctVisualsAndLiveAchievements(GameTestHelper helper) {
        var effects = CollectorEffectsCatalog.EFFECTS;
        var server = helper.getLevel().getServer();
        long awards = effects.stream().filter(effect -> effect.advancement() != null).count();
        check(awards * 2 == effects.size(),"Exactly half of the displayed effects come from achievements");
        check(effects.stream().map(effect -> effect.particle().getType()).distinct().count() == effects.size(),
                "A particle type can only appear once in the catalog");
        check(CollectorEffectsCatalog.effect("vanilla_wax_off").id().equals("electric"),"An identical spark maps to its retained visual");
        check(CollectorEffectsCatalog.effect("vanilla_wax_on").id().equals("vanilla_wax_on"),"Amber sparks retain their distinct color");
        for (var effect : effects) if (effect.advancement() != null) {
            var id = ResourceLocation.fromNamespaceAndPath(MDKCosmetic.MOD_ID,effect.advancement());
            var advancement = server.getAdvancements().get(id);
            check(advancement != null && advancement.value().display().isPresent(),"Missing achievement for " + effect.id());
            check(effect.price() == 0,"An achievement reward cannot be priced");
        }
        for (var id : List.of("sakura","enchant","crystal","vanilla_sculk_charge","vanilla_damage_indicator","vanilla_explosion",
                "vanilla_flash","vanilla_gust","vanilla_raid_omen","vanilla_sculk_charge_pop","vanilla_sculk_soul"))
            check(CollectorEffectsCatalog.effect(id).advancement() != null,"Requested effect: " + id);

        var player = AutomationGameTests.player(helper,helper.absolutePos(new BlockPos(1,2,1)));
        var prior = new CompoundTag();
        var owned = new CompoundTag();
        owned.putBoolean("vanilla_explosion_emitter",true);
        prior.put("Owned",owned);
        prior.putString("Effect","vanilla_explosion_emitter");
        player.getPersistentData().put("MDKCollectorStyle",prior);
        CollectorStyleNetwork.grantAllEffects(player);
        var style = player.getPersistentData().getCompound("MDKCollectorStyle");
        check(style.getString("Effect").equals("vanilla_explosion"),"An equipped duplicate keeps its canonical visual");
        check(!style.getCompound("Owned").contains("vanilla_explosion_emitter")
                && style.getCompound("Owned").getAllKeys().size() == effects.size(),"The admin action grants all retained effects exactly once");
        helper.succeed();
    }
}
