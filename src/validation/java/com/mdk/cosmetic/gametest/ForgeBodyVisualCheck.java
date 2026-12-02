package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.client.eyes.BodyClient;
import com.mdk.cosmetic.client.eyes.DualCombatClient;
import com.mdk.cosmetic.client.eyes.FirstPersonBody;
import com.mdk.cosmetic.combat.DualCombat;
import java.lang.reflect.Field;
import java.util.List;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.world.entity.EquipmentSlot;
import org.slf4j.LoggerFactory;

/** Local captures with the exact production JAR loaded alongside the lens fixture. */
final class ForgeBodyVisualCheck {
    private static final List<String> SHOTS = List.of("01-body-off-horizon", "02-body-on-horizon", "03-body-on-sneak-horizon",
            "04-body-on-run-horizon", "05-body-on-down-45", "06-body-on-down-80", "07-dual-horizon", "08-dual-swing");
    private static final Field VIEW = field(BodyClient.class, "view");
    private static final Field RENDERED_HANDS = field(FirstPersonBody.class, "renderedHands");
    private static int ticks;
    private static int shot;
    private static int stageTick;
    private static boolean equipped;
    private static double startZ;

    private ForgeBodyVisualCheck() {}

    static void tick(Minecraft client) {
        if (++ticks > 1200) throw new AssertionError("Timed out waiting for T4 visual captures");
        if (client.level == null || client.player == null || client.getConnection() == null || client.screen != null) return;
        var player = client.player;
        if (!equipped) {
            equipped = true;
            client.options.hideGui = true;
            client.options.setCameraType(CameraType.FIRST_PERSON);
            var commands = client.getConnection();
            commands.sendCommand("weather clear");
            commands.sendCommand("time set noon");
            commands.sendCommand("item replace entity @s armor.head with mdkcosmetic:cinder_helmet");
            commands.sendCommand("item replace entity @s armor.chest with mdkcosmetic:cinder_chestplate");
            commands.sendCommand("item replace entity @s armor.legs with mdkcosmetic:cinder_leggings");
            commands.sendCommand("item replace entity @s armor.feet with mdkcosmetic:cinder_boots");
        }
        if (player.getItemBySlot(EquipmentSlot.CHEST).isEmpty()) return;
        if (shot >= SHOTS.size()) {
            if (++stageTick >= 35) {
                client.options.hideGui = false;
                client.stop();
            }
            return;
        }
        player.setXRot(switch (shot) { case 4 -> 45f; case 5 -> 80f; default -> 0f; });
        player.setYRot(0);
        client.options.keyShift.setDown(shot == 2);
        client.options.keyUp.setDown(shot == 3);
        client.options.keySprint.setDown(shot == 3);

        if (++stageTick == 1) {
            setView(shot != 0);
            startZ = player.getZ();
            if (shot == 6) {
                client.getConnection().sendCommand("item replace entity @s weapon.mainhand with minecraft:diamond_sword");
                client.getConnection().sendCommand("item replace entity @s weapon.offhand with minecraft:netherite_sword");
            }
        }
        if (shot == 7 && stageTick == 12) {
            DualCombatClient.receive(new DualCombat.Swing(player.getId(), false, DualCombat.Move.CUT, 2, 0, 0, null));
        }
        if (stageTick != (shot == 7 ? 14 : 22)) return;
        if (shot == 2 && !player.isCrouching()) throw new AssertionError("T4 sneak was not active");
        if (shot == 3 && (!player.isSprinting() || Math.abs(startZ - player.getZ()) < .75)) throw new AssertionError("T4 sprint was not active");
        var camera = client.gameRenderer.getMainCamera();
        if (FirstPersonBody.showBody(camera) != (shot != 0)) throw new AssertionError("Incorrect first-person body state: " + SHOTS.get(shot));
        if ((getRenderedHands() != 0) != (shot != 0)) throw new AssertionError("First-person avatar pass missed: " + SHOTS.get(shot));

        String label = SHOTS.get(shot);
        Screenshot.grab(client.gameDirectory, label + ".png", client.getMainRenderTarget(), 1,
                result -> LoggerFactory.getLogger("mdkcosmetic-test").info("FORGE42_BODY_CAPTURE {} {}", label, result.getString()));
        shot++;
        stageTick = 0;
    }

    private static void setView(boolean draw) {
        try { VIEW.set(null, BodyClient.view().firstPersonBody(draw)); }
        catch (IllegalAccessException error) { throw new IllegalStateException(error); }
    }

    private static int getRenderedHands() {
        try { return RENDERED_HANDS.getInt(null); }
        catch (IllegalAccessException error) { throw new IllegalStateException(error); }
    }

    private static Field field(Class<?> owner, String name) {
        try {
            var result = owner.getDeclaredField(name);
            result.setAccessible(true);
            return result;
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException(error);
        }
    }
}
