package net.fataled.wynnstacks.client.commands;

import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fataled.wynnstacks.client.rendering.HudRender;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal;

public class Commands {

    private static final int GRADIENT_START = 0xFEFEFE;
    private static final int GRADIENT_END = 0xCDFEFE;
    private static final int DEBUFFS_COLOR = 0x71FEFE;

    public static void registerCommands() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
                dispatcher.register(literal("Wynnstacks")
                        .then(literal("Help").executes(ctx -> {
                            var player = Minecraft.getInstance().player;
                            if (player != null) player.sendSystemMessage(buildHelpText());
                            return 1;
                        }))
                        .then(literal("Demo").executes(ctx -> {
                            HudRender.pushDemo();
                            var player = Minecraft.getInstance().player;
                            if (player != null) {
                                player.sendSystemMessage(
                                        Component.translatable("commands.wynnstacks.demo.shown")
                                                .withStyle(ChatFormatting.GOLD));
                            }
                            return 1;
                        }))
                )
        );
    }

    private static Component buildHelpText() {
        MutableComponent out = Component.empty();
        gradient(out,
                Component.translatable("commands.wynnstacks.help.intro").getString(),
                GRADIENT_START, GRADIENT_END);

        out.append(Component.translatable("commands.wynnstacks.help.debuffs")
                .withStyle(s -> s.withColor(DEBUFFS_COLOR)));

        out.append(Component.translatable("commands.wynnstacks.help.satsujin")
                .withStyle(ChatFormatting.AQUA));

        return out;
    }

    private static void gradient(MutableComponent out, String text, int from, int to) {
        int len = text.length();
        for (int i = 0; i < len; i++) {
            float t = len > 1 ? (float) i / (len - 1) : 0f;
            int color = lerpColor(from, to, t);
            out.append(Component.literal(String.valueOf(text.charAt(i)))
                    .withStyle(s -> s.withColor(color)));
        }
    }

    private static int lerpColor(int from, int to, float t) {
        int fr = (from >> 16) & 0xFF, fg = (from >> 8) & 0xFF, fb = from & 0xFF;
        int tr = (to >> 16) & 0xFF, tg = (to >> 8) & 0xFF, tb = to & 0xFF;
        int r = Math.round(fr + (tr - fr) * t);
        int g = Math.round(fg + (tg - fg) * t);
        int b = Math.round(fb + (tb - fb) * t);
        return (r << 16) | (g << 8) | b;
    }
}
