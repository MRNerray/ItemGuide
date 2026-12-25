package ru.itemguide;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Properties;

/**
 * Компактный плавающий «островок» сверху по центру экрана в стиле liquid glass:
 * голова игрока, координаты и FPS. Переключается клавишей F6;
 * состояние хранится в config/itemguide-status.properties.
 */
public final class StatusHud {
    private static final int PAD_X = 7;
    private static final int PAD_Y = 5;
    private static final int GAP = 5;
    private static final int HEAD = 16;
    private static final int LINE = 9;
    private static final int TOP = 6;
    private static final int RADIUS = 9;

    // Liquid glass: тёмное полупрозрачное стекло, светлый ободок, блик и мягкая тень
    private static final int COLOR_SHADOW = 0x44000000;
    private static final int COLOR_OUTLINE = 0x66000000;
    private static final int COLOR_RIM = 0x70FFFFFF;
    private static final int COLOR_BODY = 0xA4131D27;
    private static final int COLOR_HEAD_BACK = 0x55101A24;

    private static boolean enabled = true;
    private static boolean loaded;

    private StatusHud() {
    }

    /** Разобранная раскладка панели. */
    private static final class Layout {
        final int x;
        final int y;
        final int width;
        final int height;
        final List<Text> lines;

        Layout(int x, int y, int width, int height, List<Text> lines) {
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
            this.lines = lines;
        }
    }

    // --- Настройка (включён ли островок) ---

    private static Path path() {
        return FabricLoader.getInstance().getConfigDir().resolve("itemguide-status.properties");
    }

    private static void ensureLoaded() {
        if (loaded) {
            return;
        }
        loaded = true;
        Path p = path();
        if (Files.exists(p)) {
            Properties props = new Properties();
            try (InputStream in = Files.newInputStream(p)) {
                props.load(in);
                enabled = !"false".equalsIgnoreCase(props.getProperty("enabled", "true"));
            } catch (IOException | IllegalArgumentException ignored) {
                enabled = true;
            }
        }
    }

    private static void save() {
        Path p = path();
        try {
            Files.createDirectories(p.getParent());
            Properties props = new Properties();
            props.setProperty("enabled", Boolean.toString(enabled));
            try (OutputStream out = Files.newOutputStream(p)) {
                props.store(out, "ItemGuide: floating info island");
            }
        } catch (IOException ignored) {
            // не сохранилось — не критично
        }
    }

    public static void toggle(MinecraftClient client) {
        ensureLoaded();
        enabled = !enabled;
        save();
        if (client.player != null) {
            client.player.sendMessage(
                    Text.translatable(enabled ? "hud.itemguide.toggled.on" : "hud.itemguide.toggled.off").formatted(Formatting.GRAY), true);
        }
    }

    public static boolean isVisible(MinecraftClient client) {
        if (client == null || client.player == null || client.world == null) {
            return false;
        }
        if (client.options.hudHidden || client.options.debugEnabled) {
            return false;
        }
        ensureLoaded();
        return enabled;
    }

    /** На сколько пикселей от верха экрана опустить панель помощника (0, если островок скрыт). */
    public static int reservedHeight(MinecraftClient client) {
        if (!isVisible(client)) {
            return 0;
        }
        return TOP + layout(client).height + 4;
    }

    // --- Содержимое ---

    private static String coord(double value) {
        return Integer.toString((int) Math.floor(value));
    }

    private static Layout layout(MinecraftClient client) {
        TextRenderer tr = client.textRenderer;
        PlayerEntity player = client.player;
        int screenW = client.getWindow().getScaledWidth();

        Text content = Text.empty()
                .append(Text.translatable("hud.itemguide.coords",
                        coord(player.getX()), coord(player.getY()), coord(player.getZ())).formatted(Formatting.WHITE))
                .append(Text.literal("  •  ").formatted(Formatting.DARK_GRAY))
                .append(Text.translatable("hud.itemguide.fps", client.getCurrentFps()).formatted(Formatting.GRAY));

        int maxTextW = Math.max(60, screenW - 12 - PAD_X * 2 - HEAD - GAP);
        List<Text> lines = TextUtil.wrap(tr, content, maxTextW);

        int textW = 0;
        for (Text line : lines) {
            textW = Math.max(textW, tr.getWidth(line.getString()));
        }
        int width = PAD_X * 2 + HEAD + GAP + textW;
        int textH = lines.size() * LINE + (lines.size() - 1);
        int height = PAD_Y * 2 + Math.max(HEAD, textH);
        int x = Math.max(2, (screenW - width) / 2);
        return new Layout(x, TOP, width, height, lines);
    }

    // --- Отрисовка ---

    public static void render(DrawContext context, MinecraftClient client) {
        if (!isVisible(client)) {
            return;
        }
        Layout l = layout(client);
        int x = l.x;
        int y = l.y;
        int w = l.width;
        int h = l.height;

        drawLiquidGlass(context, x, y, w, h, Math.min(RADIUS, h / 2));

        TextRenderer tr = client.textRenderer;
        int hx = x + PAD_X;
        int hy = y + (h - HEAD) / 2;

        // Голова игрока: лёгкая подложка и лицо из текстуры скина (8×8 пикселей, увеличенные вдвое)
        fillRounded(context, hx - 1, hy - 1, HEAD + 2, HEAD + 2, 4, COLOR_HEAD_BACK);
        Identifier skin = ((AbstractClientPlayerEntity) client.player).getSkinTexture();
        if (skin != null) {
            context.getMatrices().push();
            context.getMatrices().translate((double) hx, (double) hy, 0.0);
            context.getMatrices().scale(2.0F, 2.0F, 1.0F);
            context.drawTexture(skin, 0, 0, 8.0F, 8.0F, 8, 8, 64, 64);
            context.getMatrices().pop();
        }

        int tx = hx + HEAD + GAP;
        int textH = l.lines.size() * LINE + (l.lines.size() - 1);
        int ty = y + (h - textH) / 2;
        for (Text line : l.lines) {
            context.drawTextWithShadow(tr, line, tx, ty, 0xFFFFFF);
            ty += LINE + 1;
        }
    }

    /** Стеклянная капсула: тень, тёмная окантовка, светлый ободок, полупрозрачное тело, блик сверху. */
    private static void drawLiquidGlass(DrawContext context, int x, int y, int w, int h, int radius) {
        int r = Math.max(0, Math.min(radius, Math.min(w, h) / 2));

        // мягкая тень под панелью — «островок» парит над экраном
        fillRounded(context, x + 1, y + 2, w - 2, h, r, COLOR_SHADOW);
        fillRounded(context, x, y + 3, w, h, r, 0x26000000);

        // тёмная внешняя окантовка и светлый стеклянный ободок
        fillRounded(context, x - 1, y - 1, w + 2, h + 2, r + 1, COLOR_OUTLINE);
        fillRounded(context, x, y, w, h, r, COLOR_RIM);

        // тело стекла
        fillRounded(context, x + 1, y + 1, w - 2, h - 2, Math.max(0, r - 1), COLOR_BODY);

        // вертикальный блик: сверху светлее, книзу сходит на нет
        int innerH = h - 2;
        for (int i = 0; i < innerH; i++) {
            float t = 1.0F - i / (float) innerH;
            int alpha = (int) (0x30 * t * t);
            if (alpha <= 0) {
                continue;
            }
            int inset = cornerInset(Math.max(0, r - 1), i, innerH);
            context.fill(x + 1 + inset, y + 1 + i, x + w - 1 - inset, y + 2 + i, (alpha << 24) | 0xFFFFFF);
        }

        // яркая полоска-блик у верхнего края
        int glossW = Math.max(8, (w - 2 * r) / 2);
        fillRounded(context, x + r, y + 2, glossW, 2, 1, 0x48FFFFFF);
    }

    /** Закрашивает прямоугольник со скруглёнными углами (построчно). */
    private static void fillRounded(DrawContext context, int x, int y, int w, int h, int radius, int color) {
        if (w <= 0 || h <= 0) {
            return;
        }
        int r = Math.max(0, Math.min(radius, Math.min(w, h) / 2));
        for (int row = 0; row < h; row++) {
            int inset = cornerInset(r, row, h);
            context.fill(x + inset, y + row, x + w - inset, y + row + 1, color);
        }
    }

    /** Насколько отступить от края в ряду row прямоугольника высотой totalHeight со скруглением r. */
    private static int cornerInset(int r, int row, int totalHeight) {
        if (r <= 0) {
            return 0;
        }
        int fromEdge = Math.min(row, totalHeight - 1 - row);
        if (fromEdge >= r) {
            return 0;
        }
        double dy = r - fromEdge - 0.5;
        double dx = Math.sqrt(Math.max(0.0, (double) r * r - dy * dy));
        return (int) Math.round(r - dx);
    }
}
