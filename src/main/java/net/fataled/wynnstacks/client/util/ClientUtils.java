package net.fataled.wynnstacks.client.util;

import com.mojang.authlib.GameProfile;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

public final class ClientUtils {

    private ClientUtils() {}

    /** Returns the set of plain (no colours) player names in the tab list. */
    public static Set<String> getOnlinePlayerNames() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.getConnection() == null) return Set.of();

        Set<String> names = new HashSet<>();
        for (PlayerInfo info : mc.getConnection().getListedOnlinePlayers()) {
            if (info == null) continue;
            GameProfile profile = info.getProfile();
            if (profile == null) continue;
            String name = profile.name();
            if (name != null) names.add(name);
        }
        return names.isEmpty() ? Set.of() : Collections.unmodifiableSet(names);
    }
}
