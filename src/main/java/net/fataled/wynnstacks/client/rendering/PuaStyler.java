package net.fataled.wynnstacks.client.rendering;

import java.util.Map;

import net.fataled.wynnstacks.client.config.HudConfig;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;

public final class PuaStyler {

    private PuaStyler() {
    }

    private static final FontDescription PUA_FONT =
            new FontDescription.Resource(Identifier.fromNamespaceAndPath("wynnstacks", "default"));

    private static final Map<Integer, String> PROFILES = Map.ofEntries(
            Map.entry(0x271C, HudConfig.MARKED),
            Map.entry(0x2699, HudConfig.DISCOMBOBULATE),
            Map.entry(0x2620, HudConfig.POISON),
            Map.entry(0xE03A, HudConfig.TRICKS),
            Map.entry(0xE03F, HudConfig.DRAINED),
            Map.entry(0xE03D, HudConfig.ENKINDLED),
            Map.entry(0xE03C, HudConfig.CONFUSION),
            Map.entry(0xE043, HudConfig.CONTAMINATION),
            Map.entry(0x2694, HudConfig.WEAKENED),
            Map.entry(0xE04B, HudConfig.TWILIGHT),
            Map.entry(0xE015, HudConfig.VULNERABLE));

    private static HudConfig.Profile getProfile(int codePoint) {
        String key = PROFILES.get(codePoint);
        return key == null ? null : HudConfig.INSTANCE.obtain(key);
    }

    private static boolean isPUA(int cp) {
        return cp >= 0xE000 && cp <= 0xF8FF;
    }

    public static Component stylePUAOnly(String s) {
        MutableComponent out = Component.empty();
        HudConfig.Profile profile;
        int i = 0, n = s.length();
        int lastStyled = -1;
        while (i < n) {
            int cp = s.codePointAt(i);
            int cc = Character.charCount(cp);
            boolean styled = isPUA(cp) || PROFILES.containsKey(cp);
            MutableComponent seg = Component.literal(s.substring(i, i + cc));
            if (styled) {
                lastStyled = cp;
            }
            profile = getProfile(cp);
            if (profile == null) {
                profile = getProfile(lastStyled);
            }
            if (profile == null) {
                profile = HudConfig.INSTANCE.obtain(HudConfig.DEBUFF);
            }
            final boolean usePuaFont = isPUA(cp);
            final int segColor = profile.solidRgb;
            seg.withStyle(st -> usePuaFont ? st.withFont(PUA_FONT).withColor(segColor) : st.withColor(segColor));
            out.append(seg);
            i += cc;
        }
        return out;
    }
}
