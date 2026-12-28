package net.fataled.wynnstacks.client.util;

import net.fataled.wynnstacks.client.config.HudConfig;
import net.fataled.wynnstacks.client.label.MobLabelUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;

public final class RaycastUtils {

    private RaycastUtils() {}

    public static Entity getLookedAtEntity(Minecraft client, double coneAngle, boolean ignorePlayers) {
        Entity cameraEntity = client.getCameraEntity();
        if (cameraEntity == null || client.level == null) return null;

        Vec3 camPos = cameraEntity.getEyePosition(1.0f);
        Vec3 camDir = cameraEntity.getViewVector(1.0f);

        AABB scanBox = cameraEntity.getBoundingBox()
                .expandTowards(camDir.scale(HudConfig.INSTANCE.maxTargetDistance))
                .inflate(1.0);

        // Keep the broad-phase predicate cheap: text components and strings are
        // only inspected for entities that actually sit inside the view cone.
        List<Entity> candidates = client.level.getEntities(cameraEntity, scanBox, e ->
                e.isAlive()
                        && (!ignorePlayers || !(e instanceof Player))
        );

        Entity best = null;
        double bestScore = Double.MAX_VALUE;
        double maxAngle = Math.toRadians(coneAngle);

        for (Entity e : candidates) {
            Vec3 entityPos = e.position().add(0, e.getBbHeight() / 2.0, 0);
            Vec3 toEntity = entityPos.subtract(camPos).normalize();
            double dot = Math.clamp(camDir.dot(toEntity), -1.0, 1.0);
            double angle = Math.acos(dot);

            if (angle > maxAngle) continue;
            if (isDamageTextDisplay(e)) continue;

            double dist = camPos.distanceToSqr(entityPos);
            double score = Math.sqrt(dist) + angle * 5; // Angle is weighted higher than distance

            if (score < bestScore) {
                bestScore = score;
                best = e;
            }
        }

        return best;
    }

    public static boolean isDamageTextDisplay(Entity entity) {
        if (!(entity instanceof Display.TextDisplay td)) return false;
        var state = td.textRenderState();
        if (state == null) return false;
        Component text = state.text();
        if (text == null) return false;
        return MobLabelUtils.isProbablyDamageLine(text.getString());
    }
}
