package de.autobot;

import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** Sucht feindliche Mobs, laeuft hin (Baritone "follow") und schlaegt mit dem besten Schwert zu. */
public class MobKillTask implements Task {
    private final Set<EntityType<?>> types; // null = alle feindlichen
    private final int count;                // 0 = unbegrenzt
    private final String label;
    private LivingEntity target;
    private int kills, age;
    private boolean announcedNone, looting;
    private final Pickup loot = new Pickup(st -> true);

    public MobKillTask(String label, Set<EntityType<?>> types, int count) {
        this.label = label;
        this.types = types;
        this.count = count;
    }

    @Override public String name() { return "Mobkill: " + label + (count > 0 ? " x" + count : ""); }

    @Override
    public void start() {
        kills = 0;
        age = 0;
        target = null;
        announcedNone = false;
        looting = false;
        Bot.configure();
    }

    private boolean valid(LivingEntity e) {
        if (!e.isAlive()) return false;
        if (types != null) return types.contains(e.getType());
        return e.getType().getCategory() == MobCategory.MONSTER
                && e.getType() != EntityType.ENDERMAN
                && e.getType() != EntityType.ZOMBIFIED_PIGLIN;
    }

    @Override
    public void tick() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null || mc.gameMode == null) return;
        age++;

        // Nach einem Kill erst die Drops einsammeln, dann naechster Mob
        if (looting) {
            if (loot.tick(mc)) {
                loot.stop();
                looting = false;
            }
            return;
        }
        if (target != null && (!target.isAlive() || target.isRemoved())) {
            kills++;
            target = null;
            Bot.msg("Kills: " + kills + (count > 0 ? "/" + count : ""));
            if (!done()) {
                loot.start();
                looting = true;
                return;
            }
        }
        // Mob zu weit weggelaufen -> neues Ziel suchen
        if (target != null && p.distanceTo(target) > 40) target = null;
        if (done()) return;

        if (target == null) {
            List<LivingEntity> list = mc.level.getEntitiesOfClass(LivingEntity.class,
                    p.getBoundingBox().inflate(24), this::valid);
            LivingEntity best = null;
            double bestD = Double.MAX_VALUE;
            for (LivingEntity e : list) {
                double d = e.distanceToSqr(p);
                if (d < bestD) {
                    bestD = d;
                    best = e;
                }
            }
            if (best == null) {
                if (!announcedNone) {
                    Bot.msg("Keine Mobs in 24 Blöcken Umkreis - warte...");
                    announcedNone = true;
                }
                return;
            }
            announcedNone = false;
            target = best;
            final LivingEntity t = best;
            Bot.baritone().getFollowProcess().follow(e -> e == t);
        }

        // Abstand von den Augen bis zur naechsten Stelle der Hitbox (so rechnet auch das Spiel)
        Vec3 eye = p.getEyePosition();
        var box = target.getBoundingBox();
        double cx = net.minecraft.util.Mth.clamp(eye.x, box.minX, box.maxX);
        double cy = net.minecraft.util.Mth.clamp(eye.y, box.minY, box.maxY);
        double cz = net.minecraft.util.Mth.clamp(eye.z, box.minZ, box.maxZ);
        double reach = Math.sqrt((eye.x - cx) * (eye.x - cx) + (eye.y - cy) * (eye.y - cy) + (eye.z - cz) * (eye.z - cz));

        // Nur wenn Baritone gar nichts mehr tut, die Verfolgung neu starten (sonst Weg beibehalten)
        if (reach > 3.0 && age % 20 == 0 && !Bot.busy()) {
            final LivingEntity t = target;
            Bot.baritone().getFollowProcess().follow(e -> e == t);
        }
        if (reach <= 2.9) {
            selectBestSword(p);
            Vec3 aim = target.position().add(0, target.getBbHeight() * 0.6, 0);
            boolean aligned = smoothLook(p, aim);
            if ((aligned || reach < 1.5) && p.getAttackStrengthScale(0.5f) >= 1.0f) {
                mc.gameMode.attack(p, target);
                p.swing(InteractionHand.MAIN_HAND);
            }
        }
    }

    @Override public boolean done() { return count > 0 && kills >= count; }

    @Override public void stop() { Bot.cmd("cancel"); }

    private static void selectBestSword(LocalPlayer p) {
        int bestSlot = -1;
        int bestMax = -1;
        for (int i = 0; i < 9; i++) {
            ItemStack s = p.getInventory().getItem(i);
            if (s.is(ItemTags.SWORDS) && Safety.durability(s) > 0.05 && s.getMaxDamage() > bestMax) {
                bestMax = s.getMaxDamage();
                bestSlot = i;
            }
        }
        if (bestSlot >= 0) p.getInventory().setSelectedSlot(bestSlot);
    }

    /** Dreht den Kopf mit maximal 12 Grad pro Tick zum Ziel. true = (fast) ausgerichtet. */
    private static boolean smoothLook(LocalPlayer p, Vec3 pos) {
        Vec3 eye = p.getEyePosition();
        double dx = pos.x - eye.x, dy = pos.y - eye.y, dz = pos.z - eye.z;
        double h = Math.sqrt(dx * dx + dz * dz);
        float yaw = (float) Math.toDegrees(Math.atan2(dz, dx)) - 90f;
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, h));
        float dYaw = net.minecraft.util.Mth.wrapDegrees(yaw - p.getYRot());
        float dPitch = pitch - p.getXRot();
        float max = 12f;
        p.setYRot(p.getYRot() + net.minecraft.util.Mth.clamp(dYaw, -max, max));
        p.setXRot(net.minecraft.util.Mth.clamp(p.getXRot() + net.minecraft.util.Mth.clamp(dPitch, -max, max), -90f, 90f));
        return Math.abs(dYaw) < 25f && Math.abs(dPitch) < 25f;
    }
}
