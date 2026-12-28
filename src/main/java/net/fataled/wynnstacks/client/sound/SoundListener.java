package net.fataled.wynnstacks.client.sound;

import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;

import net.fataled.wynnstacks.client.config.HudConfig;
import net.fataled.wynnstacks.client.label.MobLabelUtils;
import net.fataled.wynnstacks.client.util.LoggerUtils;
import net.fataled.wynnstacks.client.util.RaycastUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEventListener;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;

public class SoundListener implements SoundEventListener {

    private static final Identifier SOUND_ONE = Identifier.parse("minecraft:block.end_portal.spawn");
    private static final Identifier SOUND_TWO = Identifier.parse("minecraft:block.enchantment_table.use");
    // How far apart the pair can be (in ticks)
    private static final int MAX_TICKS_BETWEEN = 10;
    private static final int MIN_GAP_BETWEEN_TRIGGERS = 3;
    // Coalesce multiple triggers that arrive within this window
    private static final int COALESCE_WINDOW_TICKS = 5;

    // Hard throttle heavy eval
    private static final int EVAL_COOLDOWN_TICKS = 5;

    // Light queue (sound thread -> client tick thread)
    private static final ConcurrentLinkedQueue<Long> triggerQueue = new ConcurrentLinkedQueue<>();

    private final Minecraft mc = Minecraft.getInstance();

    private volatile long lastSoundOneTick = -1000;
    private volatile long lastSoundTwoTick = -1000;
    private volatile long lastTriggerSoundTick = -1000;

    private long lastProcessedTick = -1;
    private volatile long lastEvalTick = -1000;

    // Countdown state
    private int countdownTicks = 0;
    private boolean isCountdownActive = false;
    private boolean hasSoundPlayed = false;

    // Tiny cache to avoid recomputing for the exact same looked-at entity every frame
    private int cachedEntityId = -1;
    private long cachedEntityTick = -1000;
    private static final int TARGET_CACHE_TICKS = 6;

    @Override
    public void onPlaySound(SoundInstance sound, WeighedSoundEvents set, float volume, boolean loop) {
        if (mc.player == null || mc.level == null) return;

        final Identifier id = sound.getIdentifier();
        final long tick = mc.level.getGameTime();

        // optional distance gate (can comment out for testing)
        if (!sound.isRelative()) {
            double dx = sound.getX() - mc.player.getX();
            double dy = sound.getY() - mc.player.getY();
            double dz = sound.getZ() - mc.player.getZ();
            double max = Math.max(24.0, HudConfig.INSTANCE.range + 24.0);
            if ((dx * dx + dy * dy + dz * dz) > (max * max)) return;
        }

        // update whichever timestamp matches
        if (id.equals(SOUND_ONE)) {
            lastSoundOneTick = tick;
        } else if (id.equals(SOUND_TWO)) {
            lastSoundTwoTick = tick;
        } else {
            return;
        }

        // if both sounds are close in time, trigger once
        if (!isCountdownActive
                && Math.abs(lastSoundOneTick - lastSoundTwoTick) <= MAX_TICKS_BETWEEN
                && (tick - lastTriggerSoundTick) >= MIN_GAP_BETWEEN_TRIGGERS) {
            lastTriggerSoundTick = tick;
            triggerQueue.offer(tick);
            LoggerUtils.info("[SND] pair OK: one={}, two={}, delta={}",
                    lastSoundOneTick, lastSoundTwoTick, Math.abs(lastSoundOneTick - lastSoundTwoTick));
        }
    }

    public void tick() {
        if (mc.level == null) return;
        final long tick = mc.level.getGameTime();
        if (tick == lastProcessedTick) return;
        lastProcessedTick = tick;

        // Drain & coalesce triggers into a single "effective" trigger within window
        Long trigger = null;
        Long t;
        while ((t = triggerQueue.poll()) != null) {
            if (trigger == null || (tick - t) <= COALESCE_WINDOW_TICKS) {
                trigger = t; // keep most recent within window
            }
        }

        // No new trigger or we're throttled / already active
        if (trigger == null || isCountdownActive || (tick - lastEvalTick) < EVAL_COOLDOWN_TICKS) {
            progressCountdown(tick);
            return;
        }

        lastEvalTick = tick;

        // Snapshot config once (avoid multiple volatile reads)
        final float cone = HudConfig.INSTANCE.coneAngleDeg;
        final boolean ignorePlayers = HudConfig.INSTANCE.ignorePlayers;

        Entity target = getTargetWithCache(cone, ignorePlayers, tick);
        if (target != null) {
            MobLabelUtils.LabelData data = MobLabelUtils.getLabelData(target);
            if (shouldStart(data.label(), data.statLines())) {
                startCountdown();
                LoggerUtils.info("Starting countdown");
            }
        }

        progressCountdown(tick);
    }

    private void progressCountdown(long tick) {
        if (countdownTicks > 0) {
            countdownTicks--;
            if (countdownTicks == 0) {
                isCountdownActive = false;
                if (HudConfig.INSTANCE.useEndSounds) {
                    playEndSound();
                }
            }
        }
    }

    private Entity getTargetWithCache(float cone, boolean ignorePlayers, long tick) {
        // Try a fresh raycast
        Entity e = RaycastUtils.getLookedAtEntity(mc, cone, ignorePlayers);
        if (e != null) {
            cachedEntityId = e.getId();
            cachedEntityTick = tick;
            return e;
        }

        // If raycast fails but cache is fresh, try to resolve the cached id (player moved slightly)
        if ((tick - cachedEntityTick) <= TARGET_CACHE_TICKS && cachedEntityId != -1) {
            if (mc.level != null) {
                Entity cached = mc.level.getEntity(cachedEntityId);
                if (cached != null) return cached;
            }
        }
        // Expire cache
        cachedEntityId = -1;
        return null;
    }

    private boolean shouldStart(String label, List<String> stats) {
        if (label == null || stats == null || stats.isEmpty()) return false;

        // priority name check
        boolean hasPriority = MobLabelUtils.isPriority(label);
        if (!hasPriority) return false;

        // cheap heart 4-9 check without regex
        for (String s : stats) {
            if (s == null || s.isEmpty()) continue;
            if (hasHeart4to9(s)) return true;
        }
        return false;
    }

    // Looks for U+271C '✜' followed by optional spaces and a digit 4-9.
    private static boolean hasHeart4to9(String s) {
        int len = s.length();
        for (int i = 0; i < len; ) {
            int cp = s.codePointAt(i);
            int next = i + Character.charCount(cp);
            if (cp == 0x271C) { // ✜
                // skip spaces
                int j = next;
                while (j < len) {
                    int cp2 = s.codePointAt(j);
                    if (!Character.isWhitespace(cp2)) {
                        // digit?
                        if (cp2 >= '4' && cp2 <= '9') return true;
                        break;
                    }
                    j += Character.charCount(cp2);
                }
            }
            i = next;
        }
        return false;
    }

    private void startCountdown() {
        countdownTicks = HudConfig.INSTANCE.aspectLvl2 ? 10 * 20 : 15 * 20;
        isCountdownActive = true;
        hasSoundPlayed = false;
    }

    public int getCountdownTicks() { return countdownTicks; }

    public void playEndSound() {
        if (hasSoundPlayed) return;
        mc.getSoundManager().play(
                SimpleSoundInstance.forUI(Holder.direct(SoundEvents.TRIDENT_RETURN), 1.0f, HudConfig.INSTANCE.volume)
        );
        hasSoundPlayed = true;
    }
}
