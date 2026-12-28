package net.fataled.wynnstacks.client.rendering;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fataled.wynnstacks.client.WynnstacksClient;
import net.fataled.wynnstacks.client.config.HudConfig;
import net.fataled.wynnstacks.client.label.MobLabelUtils;
import net.fataled.wynnstacks.client.util.LoggerUtils;
import net.fataled.wynnstacks.client.util.RaycastUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import static net.fataled.wynnstacks.client.rendering.PuaStyler.stylePUAOnly;

public class HudRender {
    private static final HudRender INSTANCE = new HudRender();
    private static final Identifier HUD_RENDER_LAYER =
            Identifier.fromNamespaceAndPath("wynnstacks", "hud_render_layer");
    private static final int HOLD_TICKS = 60;
    private UUID lastTargetId = null;
    private List<String> cachedLines = Collections.emptyList();
    private long holdUntilTick = 0;

    // Styled line cache: rebuilding Components for every line on every frame
    // is pure garbage once the lines and the symbol/config version are stable.
    private List<String> styledSource = null;
    private int styledSymbolVersion = Integer.MIN_VALUE;
    private List<Component> styledLines = Collections.emptyList();

    public static void registerHudCallback() {
        HudElementRegistry.attachElementAfter(VanillaHudElements.CHAT, HUD_RENDER_LAYER, INSTANCE::extractRenderState);
    }

    public static void pushDemo() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null)
            return;
        INSTANCE.cachedLines = List.of(
                "\uE03A 4",
                "HP 1000/1000",
                "Distance 12.4m");
        INSTANCE.lastTargetId = UUID.randomUUID();
        INSTANCE.holdUntilTick = mc.level.getGameTime() + 200;
    }

    public void extractRenderState(GuiGraphicsExtractor ctx) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null)
            return;

        // 1) Satsujin timer is independent of the debuff HUD toggle.
        if (HudConfig.INSTANCE.showSatsujinHud) {
            renderSatsujinHud(ctx, mc);
        }

        // 2) Nothing below is visible when the debuff HUD is disabled, so skip
        //    the raycast and label parsing entirely.
        if (!HudConfig.INSTANCE.showHud)
            return;

        // 3) Acquire target + build live lines
        Entity target = RaycastUtils.getLookedAtEntity(
                mc,
                HudConfig.INSTANCE.coneAngleDeg,
                HudConfig.INSTANCE.ignorePlayers);

        long currentTick = mc.level.getGameTime();
        List<String> liveLines = List.of();
        UUID currentId = null;

        if (target != null) {
            MobLabelUtils.LabelData data = MobLabelUtils.getLabelData(target);
            List<String> statLines = data.statLines();
            if (HudConfig.INSTANCE.debugMode) {
                LoggerUtils.info("statlines: {}", statLines);
            }
            if (!statLines.isEmpty()) {
                String label = MobLabelUtils.removeUnrenderableChars(data.label(), false).trim();

                if (MobLabelUtils.isPriority(label)) {
                    if (!label.isBlank()) {
                        statLines = new ArrayList<>(statLines);
                        statLines.addFirst(label);
                    }
                    liveLines = statLines;
                    currentId = target.getUUID();
                }
            }
        }

        // 4) Linger/cache logic
        boolean hasValidTarget = currentId != null && !liveLines.isEmpty();
        if (hasValidTarget) {
            if (!currentId.equals(lastTargetId))
                lastTargetId = currentId; // instant switch
            cachedLines = liveLines;
            holdUntilTick = currentTick + HOLD_TICKS;
        } else if (currentTick > holdUntilTick) {
            lastTargetId = null;
            cachedLines = Collections.emptyList();
        }

        // 5) Draw HUD (live or cached), movable via HudConfig x/y and scale
        if (!cachedLines.isEmpty()) {
            renderDebuffHud(ctx, mc);
        }
    }

    private void renderSatsujinHud(GuiGraphicsExtractor ctx, Minecraft mc) {
        var listener = WynnstacksClient.soundListener;
        if (!(listener != null && listener.getCountdownTicks() > 0))
            return;
        var ms = ctx.pose();
        var satsu = HudConfig.INSTANCE.obtain(HudConfig.SATSUJIN);
        float scale = satsu.scale;
        int x = HudConfig.INSTANCE.satsujinX;
        int y = HudConfig.INSTANCE.satsujinY;
        ms.pushMatrix();
        try {
            ms.scale(scale, scale);

            int drawX = Math.round(x / scale);
            int drawY = Math.round(y / scale);

            ctx.text(
                    mc.font,
                    Component.translatable("hud.wynnstacks.satsujin_timer", listener.getCountdownTicks() / 20),
                    drawX,
                    drawY,
                    satsu.solidRgb);
        } finally {
            ms.popMatrix();
        }
    }

    private void renderDebuffHud(GuiGraphicsExtractor ctx, Minecraft mc) {
        List<Component> lines = styledLines();
        if (lines.isEmpty())
            return;

        var ms = ctx.pose();
        var debuff = HudConfig.INSTANCE.obtain(HudConfig.DEBUFF);
        float scale = debuff.scale;

        int x = HudConfig.INSTANCE.x;
        int y = HudConfig.INSTANCE.y;

        ms.pushMatrix();
        try {
            ms.scale(scale, scale);

            int drawX = Math.round(x / scale);
            int drawY = Math.round(y / scale);

            int lineHeight = mc.font.lineHeight + 3;

            for (Component line : lines) {
                ctx.text(mc.font, line, drawX, drawY, -1);
                drawY += lineHeight;
            }
        } finally {
            ms.popMatrix();
        }
    }

    private List<Component> styledLines() {
        int version = HudConfig.symbolVersion();
        if (cachedLines == styledSource && version == styledSymbolVersion)
            return styledLines;

        List<Component> out = new ArrayList<>(cachedLines.size());
        for (String line : cachedLines) {
            out.add(stylePUAOnly(line));
        }
        styledSource = cachedLines;
        styledSymbolVersion = version;
        styledLines = out;
        return out;
    }
}
