package net.fataled.wynnstacks.client.config.screen;

import net.fataled.wynnstacks.client.config.HudConfig;
import net.fataled.wynnstacks.client.config.HudConfigManager;
import net.fataled.wynnstacks.client.label.MobLabelUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

import static net.fataled.wynnstacks.client.rendering.PuaStyler.stylePUAOnly;

public class HudConfigScreen extends Screen {

    private enum Category {
        GENERAL("gui.wynnstacks.category.general"),
        DEBUFF("gui.wynnstacks.category.debuff"),
        SATSUJIN("gui.wynnstacks.category.satsujin"),
        SYMBOLS("gui.wynnstacks.category.symbols"),
        COLORS("gui.wynnstacks.category.colors");

        final String translationKey;

        Category(String translationKey) {
            this.translationKey = translationKey;
        }

        Component label() {
            return Component.translatable(translationKey);
        }
    }

    private static final int SIDEBAR_W = 110;
    private static final int HEADER_H = 28;
    private static final int FOOTER_H = 30;
    private static final int PAD = 8;
    private static final int ROW_H = 20;
    private static final int GAP = 4;

    private static final int BG_OVERLAY = 0xC8000000;
    private static final int PANEL_FILL = 0xFF1A1A1F;
    private static final int PANEL_BORDER = 0xFF3A3A45;
    private static final int CAT_TITLE_RGB = 0xFFAAAAAA;
    private static final int TITLE_RGB = 0xFFFFFFFF;

    // Reverse lookup so the Colors tab can show the PUA glyph next to each named
    // profile.
    private static final Map<String, Integer> PROFILE_CODEPOINTS = Map.ofEntries(
            Map.entry(HudConfig.MARKED, 0x271C),
            Map.entry(HudConfig.DISCOMBOBULATE, 0x2699),
            Map.entry(HudConfig.POISON, 0x2620),
            Map.entry(HudConfig.TRICKS, 0xE03A),
            Map.entry(HudConfig.DRAINED, 0xE03F),
            Map.entry(HudConfig.ENKINDLED, 0xE03D),
            Map.entry(HudConfig.CONFUSION, 0xE03C),
            Map.entry(HudConfig.CONTAMINATION, 0xE043),
            Map.entry(HudConfig.WEAKENED, 0x2694),
            Map.entry(HudConfig.TWILIGHT, 0xE04B),
            Map.entry(HudConfig.VULNERABLE, 0xE015));

    private final Screen parent;
    private Category current = Category.GENERAL;
    private final List<Button> tabButtons = new ArrayList<>();

    public HudConfigScreen(Screen parent) {
        super(Component.translatable("gui.wynnstacks.config.title"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        tabButtons.clear();

        int y = HEADER_H + PAD;
        for (Category cat : Category.values()) {
            final Category captured = cat;
            Button tab = Button.builder(cat.label(), b -> selectCategory(captured))
                    .bounds(PAD, y, SIDEBAR_W - PAD * 2, ROW_H)
                    .build();
            tabButtons.add(tab);
            addRenderableWidget(tab);
            y += ROW_H + GAP;
        }
        refreshTabLabels();

        int footerY = this.height - FOOTER_H + (FOOTER_H - ROW_H) / 2;
        addRenderableWidget(Button.builder(Component.translatable("gui.wynnstacks.reset"), b -> {
            HudConfigManager.resetAndSave();
            MobLabelUtils.invalidateCache();
            this.rebuildWidgets();
        }).bounds(PAD, footerY, 60, ROW_H).build());

        addRenderableWidget(Button.builder(Component.translatable("gui.wynnstacks.done"), b -> {
            HudConfigManager.save();
            this.minecraft.gui.setScreen(parent);
        }).bounds(this.width - PAD - 60, footerY, 60, ROW_H).build());

        switch (current) {
            case GENERAL -> populateGeneral();
            case DEBUFF -> populateDebuff();
            case SATSUJIN -> populateSatsujin();
            case SYMBOLS -> populateSymbols();
            case COLORS -> populateColors();
        }
    }

    private void selectCategory(Category cat) {
        current = cat;
        this.rebuildWidgets();
    }

    private void refreshTabLabels() {
        Category[] cats = Category.values();
        for (int i = 0; i < tabButtons.size(); i++) {
            String prefix = (cats[i] == current) ? "\u25B8 " : "  ";
            tabButtons.get(i).setMessage(Component.literal(prefix).append(cats[i].label()));
        }
    }

    private int contentX() {
        return SIDEBAR_W + PAD;
    }

    private int contentY() {
        return HEADER_H + PAD + ROW_H;
    } // leave room for the category title

    private int contentWidth() {
        return this.width - SIDEBAR_W - PAD * 2;
    }

    private int contentHeight() {
        return this.height - HEADER_H - FOOTER_H - PAD * 2 - ROW_H;
    }

    /*
     * ============================================================
     * Generic widget builders
     * ============================================================
     */

    private static MutableComponent labelWithValue(String translationKey, String value) {
        return Component.translatable(translationKey).append(Component.literal(": " + value));
    }

    private AbstractSliderButton intSlider(int x, int y, int w, String labelKey,
            int initial, int min, int max,
            IntConsumer apply) {
        double v = (max == min) ? 0 : (initial - min) / (double) (max - min);
        return new AbstractSliderButton(x, y, w, ROW_H, labelWithValue(labelKey, Integer.toString(initial)), v) {
            @Override
            protected void updateMessage() {
                int curr = (int) Math.round(min + this.value * (max - min));
                setMessage(labelWithValue(labelKey, Integer.toString(curr)));
            }

            @Override
            protected void applyValue() {
                apply.accept((int) Math.round(min + this.value * (max - min)));
            }
        };
    }

    private AbstractSliderButton floatSlider(int x, int y, int w, String labelKey,
            float initial, float min, float max, String fmt,
            FloatConsumer apply) {
        double v = (max == min) ? 0 : (initial - min) / (double) (max - min);
        return new AbstractSliderButton(x, y, w, ROW_H,
                labelWithValue(labelKey, String.format(Locale.ROOT, fmt, initial)), v) {
            @Override
            protected void updateMessage() {
                float curr = (float) (min + this.value * (max - min));
                setMessage(labelWithValue(labelKey, String.format(Locale.ROOT, fmt, curr)));
            }

            @Override
            protected void applyValue() {
                float curr = (float) (min + this.value * (max - min));
                apply.accept(curr);
            }
        };
    }

    private Button toggle(int x, int y, int w, String labelKey,
            BooleanSupplier getter, Consumer<Boolean> apply) {
        return Button.builder(toggleText(labelKey, getter.getAsBoolean()), b -> {
            boolean newVal = !getter.getAsBoolean();
            apply.accept(newVal);
            b.setMessage(toggleText(labelKey, newVal));
        }).bounds(x, y, w, ROW_H).build();
    }

    private static MutableComponent toggleText(String labelKey, boolean on) {
        return Component.translatable(labelKey)
                .append(Component.literal(": "))
                .append(Component.translatable(on ? "gui.wynnstacks.on" : "gui.wynnstacks.off"));
    }

    @FunctionalInterface
    private interface FloatConsumer {
        void accept(float v);
    }

    /*
     * ============================================================
     * Category content
     * ============================================================
     */

    private void populateGeneral() {
        int x = contentX(), y = contentY();
        int w = Math.min(contentWidth(), 260);

        addRenderableWidget(floatSlider(x, y, w, "gui.wynnstacks.option.target_distance",
                HudConfig.INSTANCE.maxTargetDistance, 0f, 144f, "%.0f",
                v -> HudConfig.INSTANCE.maxTargetDistance = v));
        y += ROW_H + GAP;

        addRenderableWidget(floatSlider(x, y, w, "gui.wynnstacks.option.audio_range",
                (float) HudConfig.INSTANCE.range, 0f, 48f, "%.0f",
                v -> HudConfig.INSTANCE.range = v));
        y += ROW_H + GAP;

        addRenderableWidget(intSlider(x, y, w, "gui.wynnstacks.option.cone_angle",
                HudConfig.INSTANCE.coneAngleDeg, 0, 180,
                v -> HudConfig.INSTANCE.coneAngleDeg = v));
        y += ROW_H + GAP;

        addRenderableWidget(toggle(x, y, w, "gui.wynnstacks.option.ignore_players",
                () -> HudConfig.INSTANCE.ignorePlayers,
                v -> HudConfig.INSTANCE.ignorePlayers = v));
    }

    private void populateDebuff() {
        int x = contentX(), y = contentY();
        int w = Math.min(contentWidth(), 260);

        addRenderableWidget(toggle(x, y, w, "gui.wynnstacks.option.show_hud",
                () -> HudConfig.INSTANCE.showHud,
                v -> HudConfig.INSTANCE.showHud = v));
        y += ROW_H + GAP;

        int maxX = Math.max(1, this.width - 50);
        HudConfig.INSTANCE.x = Math.clamp(HudConfig.INSTANCE.x, 0, maxX);
        addRenderableWidget(intSlider(x, y, w, "gui.wynnstacks.option.position_x",
                HudConfig.INSTANCE.x, 0, maxX,
                v -> HudConfig.INSTANCE.x = v));
        y += ROW_H + GAP;

        int maxY = Math.max(1, this.height - 70);
        HudConfig.INSTANCE.y = Math.clamp(HudConfig.INSTANCE.y, 0, maxY);
        addRenderableWidget(intSlider(x, y, w, "gui.wynnstacks.option.position_y",
                HudConfig.INSTANCE.y, 0, maxY,
                v -> HudConfig.INSTANCE.y = v));
        y += ROW_H + GAP;

        addRenderableWidget(floatSlider(x, y, w, "gui.wynnstacks.option.scale",
                HudConfig.INSTANCE.obtain(HudConfig.DEBUFF).scale, 0.5f, 3.0f, "%.2f",
                v -> HudConfig.INSTANCE.obtain(HudConfig.DEBUFF).scale = v));
    }

    private void populateSatsujin() {
        int x = contentX(), y = contentY();
        int w = Math.min(contentWidth(), 260);

        addRenderableWidget(toggle(x, y, w, "gui.wynnstacks.option.show_hud",
                () -> HudConfig.INSTANCE.showSatsujinHud,
                v -> HudConfig.INSTANCE.showSatsujinHud = v));
        y += ROW_H + GAP;

        int maxX = Math.max(1, this.width - 50);
        HudConfig.INSTANCE.satsujinX = Math.clamp(HudConfig.INSTANCE.satsujinX, 0, maxX);
        addRenderableWidget(intSlider(x, y, w, "gui.wynnstacks.option.position_x",
                HudConfig.INSTANCE.satsujinX, 0, maxX,
                v -> HudConfig.INSTANCE.satsujinX = v));
        y += ROW_H + GAP;

        int maxY = Math.max(1, this.height - 70);
        HudConfig.INSTANCE.satsujinY = Math.clamp(HudConfig.INSTANCE.satsujinY, 0, maxY);
        addRenderableWidget(intSlider(x, y, w, "gui.wynnstacks.option.position_y",
                HudConfig.INSTANCE.satsujinY, 0, maxY,
                v -> HudConfig.INSTANCE.satsujinY = v));
        y += ROW_H + GAP;

        addRenderableWidget(floatSlider(x, y, w, "gui.wynnstacks.option.scale",
                HudConfig.INSTANCE.obtain(HudConfig.SATSUJIN).scale, 0.5f, 3.0f, "%.2f",
                v -> HudConfig.INSTANCE.obtain(HudConfig.SATSUJIN).scale = v));
        y += ROW_H + GAP;

        addRenderableWidget(floatSlider(x, y, w, "gui.wynnstacks.option.volume",
                HudConfig.INSTANCE.volume, 0f, 100f, "%.0f",
                v -> HudConfig.INSTANCE.volume = v));
        y += ROW_H + GAP;

        addRenderableWidget(toggle(x, y, w, "gui.wynnstacks.option.aspect_lvl2",
                () -> HudConfig.INSTANCE.aspectLvl2,
                v -> HudConfig.INSTANCE.aspectLvl2 = v));
        y += ROW_H + GAP;

        addRenderableWidget(toggle(x, y, w, "gui.wynnstacks.option.use_end_sounds",
                () -> HudConfig.INSTANCE.useEndSounds,
                v -> HudConfig.INSTANCE.useEndSounds = v));
    }

    private void populateSymbols() {
        int x = contentX(), startY = contentY();
        int colW = (contentWidth() - GAP) / 2;
        int col = 0;
        int y = startY;

        for (Map.Entry<String, Boolean> entry : HudConfig.INSTANCE.chosenSymbols.entrySet()) {
            String key = entry.getKey();
            String hex = key.startsWith("0x") ? key.substring(2) : key;
            int cp = Integer.parseInt(hex, 16);
            String icon = new String(Character.toChars(cp));

            Button[] holder = new Button[1];
            Runnable refresh = () -> {
                boolean on = HudConfig.INSTANCE.chosenSymbols.getOrDefault(key, false);
                String state = Component.translatable(on ? "gui.wynnstacks.on" : "gui.wynnstacks.off").getString();
                String label = icon + "  (" + hex.toUpperCase(Locale.ROOT) + ")  " + state;
                holder[0].setMessage(stylePUAOnly(label));
            };
            Button btn = Button.builder(Component.literal("..."), b -> {
                boolean newVal = !HudConfig.INSTANCE.chosenSymbols.getOrDefault(key, false);
                HudConfig.INSTANCE.chosenSymbols.put(key, newVal);
                HudConfig.bumpSymbolVersion();
                MobLabelUtils.invalidateCache();
                refresh.run();
            }).bounds(x + col * (colW + GAP), y, colW, ROW_H).build();
            holder[0] = btn;
            refresh.run();
            addRenderableWidget(btn);

            col++;
            if (col >= 2) {
                col = 0;
                y += ROW_H + GAP;
            }
        }
    }

    private void populateColors() {
        int x = contentX(), y = contentY();
        int w = contentWidth();
        int h = contentHeight();

        ProfileListWidget list = new ProfileListWidget(this.minecraft, w, h, y, 26);
        for (Map.Entry<String, HudConfig.Profile> e : HudConfig.INSTANCE.profiles.entrySet()) {
            list.addProfileEntry(new ProfileEntry(e.getKey(), e.getValue(), this.font));
        }
        list.updateSizeAndPosition(w, h, y, x);
        addRenderableWidget(list);
    }

    /*
     * ============================================================
     * Render: header, sidebar panel, category title
     * ============================================================
     */

    @Override
    public void extractBackground(GuiGraphicsExtractor ctx) {
        ctx.fill(0, 0, this.width, this.height, BG_OVERLAY);

        // Sidebar panel + borders
        ctx.fill(0, HEADER_H, SIDEBAR_W, this.height - FOOTER_H, PANEL_FILL);
        ctx.horizontalLine(0, this.width - 1, HEADER_H - 1, PANEL_BORDER);
        ctx.horizontalLine(0, this.width - 1, this.height - FOOTER_H, PANEL_BORDER);
        ctx.verticalLine(SIDEBAR_W, HEADER_H, this.height - FOOTER_H, PANEL_BORDER);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor ctx) {
        super.extractRenderState(ctx);

        // Header title
        ctx.text(this.font, this.title,
                PAD, (HEADER_H - this.font.lineHeight) / 2, TITLE_RGB);

        // Current category caption in the content area
        ctx.text(this.font, current.label(),
                contentX(), HEADER_H + PAD, CAT_TITLE_RGB);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        HudConfigManager.save();
        this.minecraft.gui.setScreen(parent);
    }

    /*
     * ============================================================
     * Colors tab: scrollable list of per-profile rows
     * ============================================================
     */

    private static class ProfileListWidget extends ContainerObjectSelectionList<ProfileEntry> {
        ProfileListWidget(Minecraft client, int width, int height, int top, int itemHeight) {
            super(client, width, height, top, itemHeight);
        }

        // Expose the protected addEntry so the screen can populate the list.
        public void addProfileEntry(ProfileEntry e) {
            this.addEntry(e);
        }

        @Override
        protected int scrollBarX() {
            return getX() + getWidth() - 6;
        }
    }

    private static class ProfileEntry extends ContainerObjectSelectionList.Entry<ProfileEntry> {
        private final String name;
        private final Component displayName;
        private final HudConfig.Profile profile;
        private final EditBox solid;
        private final EditBox outline;
        private final EditBox thickness;
        private final List<EditBox> fields;

        ProfileEntry(String name, HudConfig.Profile profile, Font font) {
            this.name = name;
            this.displayName = Component.translatable("gui.wynnstacks.profile." + name.toLowerCase(Locale.ROOT));
            this.profile = profile;
            this.solid = makeField(font, hex6(profile.solidRgb), 8);
            this.outline = makeField(font, hex6(profile.outlineRgb), 8);
            this.thickness = makeField(font, ftoa(profile.outlineThicknessPx), 6);

            this.solid.setResponder(t -> {
                Integer v = parseHex(t);
                if (v != null) {
                    profile.solidRgb = v;
                    HudConfig.bumpSymbolVersion();
                }
            });
            this.outline.setResponder(t -> {
                Integer v = parseHex(t);
                if (v != null) {
                    profile.outlineRgb = v;
                    HudConfig.bumpSymbolVersion();
                }
            });
            this.thickness.setResponder(t -> {
                try {
                    profile.outlineThicknessPx = Math.max(0f, Float.parseFloat(t));
                    HudConfig.bumpSymbolVersion();
                } catch (NumberFormatException ignored) {
                }
            });

            this.fields = List.of(solid, outline, thickness);
        }

        private static EditBox makeField(Font font, String initial, int maxLen) {
            EditBox tf = new EditBox(font, 0, 0, 56, 18, Component.empty());
            tf.setMaxLength(maxLen);
            tf.setValue(initial);
            return tf;
        }

        private static String hex6(int rgb) {
            return String.format(Locale.ROOT, "%06X", rgb & 0xFFFFFF);
        }

        private static String ftoa(float v) {
            return (v % 1f == 0f) ? Integer.toString((int) v) : String.format(Locale.ROOT, "%.1f", v);
        }

        private static Integer parseHex(String raw) {
            String s = raw.trim();
            if (s.startsWith("#"))
                s = s.substring(1);
            else if (s.startsWith("0x") || s.startsWith("0X"))
                s = s.substring(2);
            if (s.length() != 6)
                return null;
            for (int i = 0; i < 6; i++) {
                if (Character.digit(s.charAt(i), 16) < 0)
                    return null;
            }
            try {
                return Integer.parseInt(s, 16) & 0xFFFFFF;
            } catch (NumberFormatException e) {
                return null;
            }
        }

        @Override
        public void extractContent(GuiGraphicsExtractor ctx, boolean hovered) {
            var font = Minecraft.getInstance().font;

            int x = getContentX();
            int y = getContentY();
            int entryHeight = getContentHeight();

            // Glyph (if this profile maps to a stat symbol)
            Integer cp = PROFILE_CODEPOINTS.get(name);
            int textX = x + 4;
            int textY = y + (entryHeight - font.lineHeight) / 2;
            if (cp != null) {
                Component glyph = stylePUAOnly(new String(Character.toChars(cp)));
                ctx.text(font, glyph, textX, textY, 0xFFFFFFFF);
                textX += 14;
            }
            ctx.text(font, displayName, textX, textY, 0xFFEEEEEE);

            // Live swatch reflecting profile.solidRgb
            int swatchX = x + 100;
            int swatchY = y + (entryHeight - 18) / 2;
            ctx.fill(swatchX, swatchY, swatchX + 18, swatchY + 18, 0xFF000000 | (profile.solidRgb & 0xFFFFFF));
            // Border around swatch
            int swatchEdge = 0xFF555555;
            ctx.fill(swatchX - 1, swatchY - 1, swatchX + 19, swatchY, swatchEdge); // top
            ctx.fill(swatchX - 1, swatchY + 18, swatchX + 19, swatchY + 19, swatchEdge); // bottom
            ctx.fill(swatchX - 1, swatchY, swatchX, swatchY + 18, swatchEdge); // left
            ctx.fill(swatchX + 18, swatchY, swatchX + 19, swatchY + 18, swatchEdge); // right

            // Position + render text fields
            int fieldsX = swatchX + 26;
            int fieldsY = y + (entryHeight - 18) / 2;
            solid.setX(fieldsX);
            solid.setY(fieldsY);
            solid.setWidth(56);
            outline.setX(fieldsX + 62);
            outline.setY(fieldsY);
            outline.setWidth(56);
            thickness.setX(fieldsX + 124);
            thickness.setY(fieldsY);
            thickness.setWidth(36);
            solid.extractRenderState(ctx);
            outline.extractRenderState(ctx);
            thickness.extractRenderState(ctx);
        }

        @Override
        public List<? extends GuiEventListener> children() {
            return fields;
        }

        @Override
        public List<? extends NarratableEntry> narratables() {
            return fields;
        }
    }
}
