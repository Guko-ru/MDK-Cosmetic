package com.mdk.cosmetic.client;

import com.mdk.cosmetic.MDKCosmetic;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import com.mdk.cosmetic.client.HudLayerIds;

@EventBusSubscriber(modid = MDKCosmetic.MOD_ID, value = Dist.CLIENT)
public final class CollectorStatusHud {
    private static final int WIDTH = 89;
    private static final int HEIGHT = 10;
    private static final int ROW = 12;
    private static final int GOLD = 0xfff1c774;
    private static final int INK = 0xfff8ebe4;
    private static final int BORDER = 0xff514751;
    private static final EquipmentSlot[] PLATES = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };
    private static final int[][] PLATE_PIXELS = {
            {14,17,17,27,0}, {27,31,14,14,14}, {31,21,21,17,17}, {18,18,18,27,27}
    };
    private static final int[] HEALTH_PIXELS = {4,4,31,4,4};
    private static final int[] FOOD_PIXELS = {24,26,31,14,4};
    private static final StatusAnimation HEALTH = new StatusAnimation();
    private static final StatusAnimation FOOD = new StatusAnimation();
    private static final SaturationClock SATURATION = new SaturationClock();
    private static java.lang.ref.WeakReference<Player> lastPlayer = new java.lang.ref.WeakReference<>(null);

    private CollectorStatusHud() {}

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void render(net.neoforged.neoforge.client.event.RenderGuiLayerEvent.Pre event) {
        boolean canceled = false;
        listener: {
            var name = event.getName();
            boolean health = name.equals(HudLayerIds.PLAYER_HEALTH);
            boolean armor = name.equals(HudLayerIds.ARMOR_LEVEL);
            boolean food = name.equals(HudLayerIds.FOOD_LEVEL);
            if (!health && !armor && !food) break listener;
    
            var mc = Minecraft.getInstance();
            if (mc.gui.hud.isHidden() || mc.gameMode == null || !mc.gameMode.canHurtPlayer()
                    || !(mc.getCameraEntity() instanceof Player player) || player.isSpectator()) break listener;
            if (player != lastPlayer.get()) {
                HEALTH.initialized = FOOD.initialized = false;
                SATURATION.reset();
                lastPlayer = new java.lang.ref.WeakReference<>(player);
            }
    
            canceled = true;
            var g = event.getGuiGraphics();
            int middle = g.guiWidth() / 2;
            int width = Math.min(WIDTH, middle - 5);
            if (width < 36) break listener;
            long millis = net.minecraft.util.Util.getMillis();
            if (health) {
                health(g, player, middle - width - 2, g.guiHeight() - (armor ? 49 : 39), width, millis);
    
            } else if (armor) {
                if (armor(g, player, middle - width - 2, g.guiHeight() - (armor ? 49 : 39), width)) {
    
                }
            } else if (!(player.getVehicle() instanceof LivingEntity)) {
                food(g, player, middle + 2, g.guiHeight() - 39, width, millis);
    
            }
        
        }
        if (canceled) event.setCanceled(true);
    }

    private static void health(GuiGraphicsExtractor g, Player player, int x, int y, int width, long millis) {
        float hp = player.getHealth();
        float max = player.getMaxHealth();
        float absorption = player.getAbsorptionAmount();
        HEALTH.update(hp / Math.max(max, 1), millis);

        panel(g, x, y, width);
        int top = 0xffdf5869;
        int bottom = 0xff832c43;
        if (player.hasEffect(MobEffects.POISON)) {
            top = 0xff8b9d57;
            bottom = 0xff4a582c;
        } else if (player.hasEffect(MobEffects.WITHER)) {
            top = 0xff857086;
            bottom = 0xff4a3e51;
        }
        bar(g, x, y, width, HEALTH, millis, top, bottom, 0xff62314a);
        if (absorption > 0) goldEdge(g, x, y, width, 1, millis);
        pixels(g, x + 4, y + 2, HEALTH_PIXELS, absorption > 0 ? GOLD : INK);
        String value = number(hp) + "/" + number(max);
        String bonus = absorption > 0 ? "+" + number(absorption) : "";
        text(g, x + 12, y, width - 15, value, bonus);
    }

    private static boolean armor(GuiGraphicsExtractor g, Player player, int x, int y, int width) {
        int armor = player.getArmorValue();
        boolean equipped = false;
        for (var slot : PLATES) equipped |= !player.getItemBySlot(slot).isEmpty();
        if (!equipped && armor == 0) return false;
        panel(g, x, y, width);
        int cells = width - 19;
        for (int i = 0; i < PLATES.length; i++) {
            int a = x + 2 + cells * i / PLATES.length;
            int b = x + 2 + cells * (i + 1) / PLATES.length - 1;
            var item = player.getItemBySlot(PLATES[i]);
            float life = item.isEmpty() ? 0 : item.isDamageableItem()
                    ? Mth.clamp(1 - item.getDamageValue() / (float)item.getMaxDamage(), 0, 1) : 1;
            g.fill(a, y + 2, b, y + 8, 0xff282834);
            int end = a + Math.round((b - a) * life);
            if (end > a) {
                int tint = life <= .2f ? 0xffcc675d : life <= .5f ? 0xffc19b67 : 0xff67898e;
                g.fillGradient(a, y + 2, end, y + 8, tint, 0xff333a47);
            }
            if (b - a >= 5)
                pixels(g, (a + b - 5) / 2, y + 2, PLATE_PIXELS[i], item.isEmpty() ? 0xff605c67 : INK);
        }
        text(g, x + cells + 3, y, width - cells - 5, Integer.toString(armor), "");
        return true;
    }

    private static void food(GuiGraphicsExtractor g, Player player, int x, int y, int width, long millis) {
        var data = player.getFoodData();
        int level = data.getFoodLevel();
        float saturation = data.getSaturationLevel();
        FOOD.update(level / 20f, millis);
        long seconds = SATURATION.observe(player.level().getGameTime(), saturation);

        panel(g, x, y, width);
        boolean hunger = player.hasEffect(MobEffects.HUNGER);
        bar(g, x, y, width, FOOD, millis, hunger ? 0xffa3a05d : 0xffdca061, 0xff704228, 0xff644335);
        if (saturation > 0) goldEdge(g, x, y, width, Mth.clamp(saturation / 20f, 0, 1), millis);
        pixels(g, x + 4, y + 2, FOOD_PIXELS, saturation > 0 ? GOLD : INK);
        String reserve = saturation <= 0 ? "" : seconds >= 0 ? "~" + seconds / 60 + ":" + twoDigits(seconds % 60)
                : number(saturation);
        text(g, x + 12, y, width - 15, level + "/20", reserve);
    }

    private static String number(float value) {
        return Math.abs(value - Math.round(value)) < .045f ? Integer.toString(Math.round(value))
                : String.format(Locale.ROOT, "%.1f", value);
    }

    private static String twoDigits(long value) { return value < 10 ? "0" + value : Long.toString(value); }

    private static void panel(GuiGraphicsExtractor g, int x, int y, int width) {
        g.fill(x, y + 1, x + width, y + HEIGHT - 1, 0xee191620);
        g.fill(x + 1, y, x + width - 1, y + HEIGHT, 0xee191620);
        g.fill(x + 1, y, x + width - 1, y + 1, BORDER);
        g.fill(x + 1, y + HEIGHT - 1, x + width - 1, y + HEIGHT, BORDER);
        g.fill(x, y + 1, x + 1, y + HEIGHT - 1, BORDER);
        g.fill(x + width - 1, y + 1, x + width, y + HEIGHT - 1, BORDER);
    }

    private static void bar(GuiGraphicsExtractor g, int x, int y, int width, StatusAnimation animation,
                            long millis, int top, int bottom, int trail) {
        int inner = width - 4;
        int foreground = x + 2 + Math.round(inner * animation.fill);
        int after = x + 2 + Math.round(inner * animation.trail);
        if (after > foreground) g.fill(foreground, y + 2, after, y + 8, trail);
        if (foreground <= x + 2) return;
        g.fillGradient(x + 2, y + 2, foreground, y + 8, top, bottom);
        int gleam = x + 2 + (int)(millis / 32 % inner);
        if (gleam < foreground) g.fill(gleam, y + 2, Math.min(gleam + 7, foreground), y + 3, 0x52ffdec2);
    }

    private static void goldEdge(GuiGraphicsExtractor g, int x, int y, int width, float fraction, long now) {
        int end = x + 1 + Math.max(2, Math.round((width - 2) * fraction));
        g.fill(x, y + 1, x + 1, y + HEIGHT - 1, 0xffb38348);
        g.fill(x + 1, y, end, y + 1, 0xffb38348);
        g.fill(x + 1, y + HEIGHT - 1, end, y + HEIGHT, 0xffb38348);
        if (fraction >= 1) g.fill(x + width - 1, y + 1, x + width, y + HEIGHT - 1, 0xffb38348);
        int shine = x + 1 + (int)(now / 23 % (end - x - 1));
        g.fill(shine, y, Math.min(end, shine + 9), y + 1, GOLD);
        int mirror = end - 1 - (shine - x - 1);
        g.fill(Math.max(x + 1, mirror - 7), y + HEIGHT - 1, mirror + 1, y + HEIGHT, GOLD);
    }

    private static void pixels(GuiGraphicsExtractor g, int x, int y, int[] pixels, int color) {
        for (int row = 0; row < pixels.length; row++) {
            for (int col = 0; col < 5; col++) {
                if ((pixels[row] & (16 >> col)) != 0) g.fill(x + col, y + row, x + col + 1, y + row + 1, color);
            }
        }
    }

    private static void text(GuiGraphicsExtractor g, int x, int y, int room, String white, String gold) {
        var font = Minecraft.getInstance().font;
        int whiteWidth = font.width(white);
        int gap = gold.isEmpty() ? 0 : 3;
        int total = whiteWidth + gap + font.width(gold);
        float scale = Math.min(.8f, room / (float)total);
        g.pose().pushMatrix();
        g.pose().translate(x + (room - total * scale) / 2f, y + 1.7f);
        g.pose().scale(scale,scale);
        g.text(font, white, 0, 0, INK, true);
        if (!gold.isEmpty()) g.text(font, gold, whiteWidth + gap, 0, GOLD, true);
        g.pose().popMatrix();
    }

    private static final class StatusAnimation {
        private float fill, trail;
        private long previous;
        private boolean initialized;

        void update(float value, long now) {
            value = Mth.clamp(value, 0, 1);
            if (!initialized) {
                fill = trail = value;
                initialized = true;
            }
            float step = Mth.clamp(now - previous, 0, 100);
            fill = Mth.lerp((float)(1 - Math.exp(-step / 75)), fill, value);
            trail = Math.max(fill, Mth.lerp((float)(1 - Math.exp(-step / 285)), trail, value));
            previous = now;
        }
    }

    /** Saturation is spent by exhaustion rather than a fixed timer. Estimate from repeated server updates. */
    private static final class SaturationClock {
        private long lastLoss = -1;
        private float last;
        private float rate;
        private long lastTick = -1;

        void reset() {
            lastLoss = -1;
            lastTick = -1;
            rate = 0;
        }

        long observe(long tick, float value) {
            if (lastTick == tick) return estimate(tick, value);
            if (lastTick < 0 || tick < lastTick || value > last || tick - lastLoss > 300) {
                lastLoss = -1;
                rate = 0;
            }
            if (lastTick >= 0 && value < last) {
                if (lastLoss >= 0 && tick > lastLoss) {
                    float observedRate = (last - value) / (tick - lastLoss);
                    rate = rate == 0 ? observedRate : Mth.lerp(.35f, rate, observedRate);
                }
                lastLoss = tick;
            }
            lastTick = tick;
            last = value;
            return estimate(tick, value);
        }

        private long estimate(long tick, float value) {
            if (rate <= 0 || tick - lastLoss > Math.clamp(2 / rate, 40, 300)) return -1;
            return Math.max(1, (long)Math.ceil((value / rate - (tick - lastLoss)) / 20));
        }
    }
}
