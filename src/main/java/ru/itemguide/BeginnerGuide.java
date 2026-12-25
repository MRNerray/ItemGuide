package ru.itemguide;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.toast.SystemToast;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

/**
 * «Помощник новичка»: пошаговые подсказки для первого мира выживания.
 * <p>
 * Компактная панель в левом верхнем углу показывает текущий шаг; шаг засчитывается,
 * когда нужный предмет появляется в инвентаре. Клавиша F9 открывает экран «Подробнее»
 * с полной инструкцией, списком предметов и рецептом. Шаги совпадают с цепочкой
 * достижений из data/itemguide/advancements/guide.
 * Прогресс хранится по мирам в config/itemguide-guide.properties.
 * Звук при выполнении шага не проигрывается.
 */
public final class BeginnerGuide {

    /** Один шаг: что нужно получить и какие тексты показать. */
    static final class Step {
        final String id;
        final Item icon;
        final List<Item> targets;

        Step(String id, Item icon, Item... targets) {
            this.id = id;
            this.icon = icon;
            this.targets = List.of(targets);
        }

        String titleKey() {
            return "guide.step." + id + ".title";
        }

        String descKey() {
            return "guide.step." + id + ".desc";
        }

        String hintKey() {
            return "guide.step." + id + ".hint";
        }
    }

    private static final List<Step> STEPS = createSteps();

    private static boolean enabled = true;
    private static int stepIndex;
    private static String worldKey;
    private static boolean welcomed;
    private static int tickCounter;

    private static boolean storeLoaded;
    private static final Properties STORE = new Properties();

    private BeginnerGuide() {
    }

    private static List<Step> createSteps() {
        List<Step> steps = new ArrayList<>();
        steps.add(new Step("first_log", Items.OAK_LOG,
                Items.OAK_LOG, Items.SPRUCE_LOG, Items.BIRCH_LOG, Items.JUNGLE_LOG, Items.ACACIA_LOG,
                Items.DARK_OAK_LOG, Items.MANGROVE_LOG, Items.CHERRY_LOG, Items.CRIMSON_STEM, Items.WARPED_STEM));
        steps.add(new Step("planks", Items.OAK_PLANKS,
                Items.OAK_PLANKS, Items.SPRUCE_PLANKS, Items.BIRCH_PLANKS, Items.JUNGLE_PLANKS, Items.ACACIA_PLANKS,
                Items.DARK_OAK_PLANKS, Items.MANGROVE_PLANKS, Items.CHERRY_PLANKS, Items.BAMBOO_PLANKS,
                Items.CRIMSON_PLANKS, Items.WARPED_PLANKS));
        steps.add(new Step("sticks", Items.STICK, Items.STICK));
        steps.add(new Step("crafting_table", Items.CRAFTING_TABLE, Items.CRAFTING_TABLE));
        steps.add(new Step("wooden_tool", Items.WOODEN_PICKAXE, Items.WOODEN_PICKAXE, Items.WOODEN_AXE));
        steps.add(new Step("cobblestone", Items.COBBLESTONE, Items.COBBLESTONE));
        steps.add(new Step("stone_pickaxe", Items.STONE_PICKAXE, Items.STONE_PICKAXE));
        steps.add(new Step("furnace", Items.FURNACE, Items.FURNACE));
        steps.add(new Step("torch", Items.TORCH, Items.TORCH));
        steps.add(new Step("raw_iron", Items.RAW_IRON, Items.RAW_IRON));
        steps.add(new Step("iron_ingot", Items.IRON_INGOT, Items.IRON_INGOT));
        steps.add(new Step("iron_pickaxe", Items.IRON_PICKAXE, Items.IRON_PICKAXE));
        steps.add(new Step("diamond", Items.DIAMOND, Items.DIAMOND));
        steps.add(new Step("diamond_pickaxe", Items.DIAMOND_PICKAXE, Items.DIAMOND_PICKAXE));
        return steps;
    }

    // --- Доступ для экрана «Подробнее» ---

    static int stepCount() {
        return STEPS.size();
    }

    static int currentStep() {
        return stepIndex;
    }

    static Step step(int index) {
        return STEPS.get(index);
    }

    // --- Сохранение прогресса ---

    private static Path storePath() {
        return FabricLoader.getInstance().getConfigDir().resolve("itemguide-guide.properties");
    }

    private static void ensureStore() {
        if (storeLoaded) {
            return;
        }
        storeLoaded = true;
        Path path = storePath();
        if (Files.exists(path)) {
            try (InputStream in = Files.newInputStream(path)) {
                STORE.load(in);
            } catch (IOException | IllegalArgumentException ignored) {
                // повреждённый файл просто игнорируем — помощник начнёт с первого шага
            }
        }
        enabled = !"false".equalsIgnoreCase(STORE.getProperty("enabled", "true"));
    }

    private static void saveStore() {
        Path path = storePath();
        try {
            Files.createDirectories(path.getParent());
            STORE.setProperty("enabled", Boolean.toString(enabled));
            if (worldKey != null) {
                STORE.setProperty(worldKey, Integer.toString(stepIndex));
            }
            try (OutputStream out = Files.newOutputStream(path)) {
                STORE.store(out, "ItemGuide: beginner guide progress");
            }
        } catch (IOException ignored) {
            // не сохранилось — не критично, прогресс просто не переживёт перезапуск
        }
    }

    // --- Мир и инвентарь ---

    private static String worldKey(MinecraftClient client) {
        if (client.getServer() != null) {
            try {
                return "sp:" + client.getServer().getSaveProperties().getLevelName();
            } catch (RuntimeException e) {
                return "sp:unknown";
            }
        }
        if (client.getCurrentServerEntry() != null) {
            return "mp:" + client.getCurrentServerEntry().address;
        }
        return null;
    }

    private static boolean isSurvival(PlayerEntity player) {
        return !player.isCreative() && !player.isSpectator();
    }

    private static boolean hasItem(PlayerEntity player, Step step) {
        PlayerInventory inventory = player.getInventory();
        for (int i = 0; i < inventory.size(); i++) {
            ItemStack stack = inventory.getStack(i);
            if (!stack.isEmpty() && step.targets.contains(stack.getItem())) {
                return true;
            }
        }
        return false;
    }

    // --- Основная логика (вызывается каждый клиентский тик) ---

    public static void tick(MinecraftClient client) {
        ensureStore();
        if (client.player == null || client.world == null) {
            worldKey = null;
            welcomed = false;
            return;
        }
        String key = worldKey(client);
        if (key == null) {
            return;
        }
        if (!key.equals(worldKey)) {
            // Зашли в другой мир — загружаем сохранённый прогресс
            worldKey = key;
            welcomed = false;
            int saved;
            try {
                saved = Integer.parseInt(STORE.getProperty(key, "0").trim());
            } catch (NumberFormatException e) {
                saved = 0;
            }
            stepIndex = Math.max(0, Math.min(STEPS.size(), saved));

            // Догоняем шаги, которые игрок уже выполнил (например, поставил мод в старый мир)
            boolean changed = false;
            while (stepIndex < STEPS.size() && hasItem(client.player, STEPS.get(stepIndex))) {
                stepIndex++;
                changed = true;
            }
            if (changed) {
                saveStore();
            }
        }

        if (!isSurvival(client.player) || !enabled) {
            return;
        }

        if (!welcomed) {
            welcomed = true;
            client.player.sendMessage(Text.translatable("guide.chat.welcome",
                    ItemGuideClient.toggleKeyName(), ItemGuideClient.detailsKeyName()).formatted(Formatting.GOLD), false);
        }

        tickCounter++;
        if (tickCounter % 10 != 0 || stepIndex >= STEPS.size()) {
            return;
        }

        Step step = STEPS.get(stepIndex);
        if (hasItem(client.player, step)) {
            stepIndex++;
            saveStore();
            // Тост без звука: пользователь просил не проигрывать звук при выполнении шага
            SystemToast.add(client.getToastManager(), SystemToast.Type.TUTORIAL_HINT,
                    Text.translatable("guide.toast.done.title").formatted(Formatting.GOLD),
                    Text.translatable(step.titleKey()));
            if (stepIndex >= STEPS.size()) {
                client.player.sendMessage(Text.translatable("guide.all.done").formatted(Formatting.GOLD), false);
            }
        }
    }

    /** Клавиша-переключатель подсказок (F7). */
    public static void toggle(MinecraftClient client) {
        ensureStore();
        enabled = !enabled;
        saveStore();
        if (client.player != null) {
            client.player.sendMessage(
                    Text.translatable(enabled ? "guide.chat.toggled.on" : "guide.chat.toggled.off").formatted(Formatting.GRAY), true);
        }
    }

    // --- Компактная панель HUD ---

    public static void renderHud(DrawContext context, MinecraftClient client) {
        if (client == null || client.player == null || client.world == null) {
            return;
        }
        if (client.options.hudHidden || client.options.debugEnabled) {
            return;
        }
        if (!isSurvival(client.player)) {
            return;
        }
        ensureStore();
        if (!enabled || worldKey == null) {
            return;
        }

        TextRenderer tr = client.textRenderer;
        int lineH = 10;
        int pad = 5;
        int textWidth = Math.min(196, Math.max(110, context.getScaledWindowWidth() - 12));
        int x = 6;
        // Если сверху показан «островок» с информацией, панель помощника располагается под ним
        int y = Math.max(6, StatusHud.reservedHeight(client));

        boolean done = stepIndex >= STEPS.size();
        Step step = done ? null : STEPS.get(stepIndex);

        Text header;
        Text title;
        Text desc;
        if (done) {
            header = Text.translatable("guide.hud.title").formatted(Formatting.GOLD);
            title = Text.translatable("guide.done.title").formatted(Formatting.WHITE);
            desc = Text.translatable("guide.done.desc").formatted(Formatting.WHITE);
        } else {
            header = Text.translatable("guide.hud.header", stepIndex + 1, STEPS.size()).formatted(Formatting.GOLD);
            title = Text.translatable(step.titleKey()).formatted(Formatting.WHITE);
            desc = Text.translatable(step.descKey()).formatted(Formatting.WHITE);
        }
        Text footer = Text.translatable("guide.hud.more", ItemGuideClient.detailsKeyName()).formatted(Formatting.DARK_GRAY);

        int innerW = textWidth - (done ? 0 : 22);
        List<Text> titleLines = TextUtil.wrap(tr, title, innerW);
        List<Text> descLines = TextUtil.wrap(tr, desc, innerW);
        List<Text> footerLines = TextUtil.wrap(tr, footer, innerW);

        int contentH = lineH;
        if (!done) {
            contentH += 2 + 4;
        }
        contentH += 3 + titleLines.size() * lineH + 2 + descLines.size() * lineH + 2 + footerLines.size() * lineH;
        int panelW = textWidth + pad * 2;
        int panelH = pad * 2 + contentH;

        context.fill(x, y, x + panelW, y + panelH, 0xB0101418);
        context.drawBorder(x, y, panelW, panelH, 0xFF3A4A5A);

        int cx = x + pad;
        int cy = y + pad;
        context.drawTextWithShadow(tr, header, cx, cy, 0xFFFFFF);
        if (!done) {
            context.drawItem(new ItemStack(step.icon), x + panelW - pad - 16, cy - 3);
        }
        cy += lineH;
        if (!done) {
            cy += 2;
            context.fill(cx, cy, cx + innerW, cy + 3, 0xFF2A3440);
            int filled = innerW * stepIndex / STEPS.size();
            if (filled > 0) {
                context.fill(cx, cy, cx + filled, cy + 3, 0xFFE8C060);
            }
            cy += 4;
        }
        cy += 3;

        for (Text line : titleLines) {
            context.drawTextWithShadow(tr, line, cx, cy, 0xFFFFFF);
            cy += lineH;
        }
        cy += 2;
        for (Text line : descLines) {
            context.drawTextWithShadow(tr, line, cx, cy, 0xFFFFFF);
            cy += lineH;
        }
        cy += 2;
        for (Text line : footerLines) {
            context.drawTextWithShadow(tr, line, cx, cy, 0xFFFFFF);
            cy += lineH;
        }
    }
}
