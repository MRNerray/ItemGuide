package ru.itemguide;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroup;
import net.minecraft.item.ItemGroups;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Rarity;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Собирает справочные сведения о предмете/блоке для панели информации.
 * Вся работа с реестрами Minecraft изолирована здесь: при переносе на другую
 * версию игры обычно достаточно поправить только этот класс.
 */
public final class ItemFacts {
    /** Кэш: предмет -> названия творческих вкладок, где он встречается. */
    private static final Map<Item, List<String>> CREATIVE_TABS = new HashMap<>();

    /** Представители классов инструментов для проверки, чем эффективно добывается блок. */
    private static final Item[] TOOL_SAMPLES = {
            Items.WOODEN_PICKAXE,
            Items.WOODEN_AXE,
            Items.WOODEN_SHOVEL,
            Items.WOODEN_HOE,
            Items.WOODEN_SWORD,
            Items.SHEARS
    };

    private static final String[] TOOL_KEYS = {
            "info.tool.pickaxe",
            "info.tool.axe",
            "info.tool.shovel",
            "info.tool.hoe",
            "info.tool.sword",
            "info.tool.shears"
    };

    private ItemFacts() {
    }

    /**
     * Заполняет содержимое творческих вкладок (как это делает ванильный экран творческого инвентаря).
     * Без этого вызова списки предметов во вкладках пустые, пока игрок не откроет творческий инвентарь.
     */
    public static void refreshCreativeTabs(MinecraftClient client) {
        if (client.world == null || client.player == null) {
            return;
        }
        ItemGroups.updateDisplayContext(
                client.world.getEnabledFeatures(),
                client.player.isCreativeLevelTwoOp(),
                client.world.getRegistryManager()
        );
        CREATIVE_TABS.clear();
    }

    /**
     * Возвращает строки панели информации: каждая строка — готовый Text.
     */
    public static List<Text> describe(Item item) {
        ItemStack stack = new ItemStack(item);
        List<Text> lines = new ArrayList<>();

        lines.add(Text.translatable("info.id", Registries.ITEM.getId(item).toString()).formatted(Formatting.DARK_GRAY));
        lines.add(Text.translatable("info.stack", item.getMaxCount()));
        if (item.getMaxDamage() > 0) {
            lines.add(Text.translatable("info.durability", item.getMaxDamage()));
        }
        lines.add(Text.translatable("info.rarity", rarityText(item.getRarity(stack))));

        List<String> tabs = creativeTabs(item);
        if (tabs.isEmpty()) {
            lines.add(Text.translatable("info.tabs.none").formatted(Formatting.GRAY));
        } else {
            lines.add(Text.translatable("info.tabs", String.join(", ", tabs)));
        }

        if (item instanceof BlockItem blockItem) {
            Block block = blockItem.getBlock();
            BlockState state = block.getDefaultState();

            lines.add(Text.empty());
            lines.add(Text.translatable("info.block").formatted(Formatting.GOLD));

            float hardness = block.getHardness();
            if (hardness < 0.0F) {
                lines.add(Text.translatable("info.hardness.unbreakable"));
            } else {
                lines.add(Text.translatable("info.hardness", formatNumber(hardness)));
            }
            lines.add(Text.translatable("info.blast", formatNumber(block.getBlastResistance())));

            String tools = effectiveTools(state);
            if (!tools.isEmpty()) {
                lines.add(Text.translatable("info.tool", tools));
            } else {
                lines.add(Text.translatable("info.tool", Text.translatable("info.tool.none")));
            }
            if (state.isToolRequired()) {
                lines.add(Text.translatable("info.tool.required").formatted(Formatting.YELLOW));
            }
        }

        return lines;
    }

    private static Text rarityText(Rarity rarity) {
        return switch (rarity) {
            case UNCOMMON -> Text.translatable("info.rarity.uncommon");
            case RARE -> Text.translatable("info.rarity.rare");
            case EPIC -> Text.translatable("info.rarity.epic");
            default -> Text.translatable("info.rarity.common");
        };
    }

    /** Находит творческие вкладки, в которых показывается предмет. Результат кэшируется. */
    private static List<String> creativeTabs(Item item) {
        return CREATIVE_TABS.computeIfAbsent(item, target -> {
            List<String> result = new ArrayList<>();
            for (ItemGroup group : ItemGroups.getGroups()) {
                // Только обычные творческие вкладки (CATEGORY).
                // SEARCH содержит вообще все предметы, HOTBAR и INVENTORY — служебные.
                if (group == null || group.getType() != ItemGroup.Type.CATEGORY) {
                    continue;
                }
                for (ItemStack stack : group.getDisplayStacks()) {
                    if (stack.isOf(target)) {
                        result.add(group.getDisplayName().getString());
                        break;
                    }
                }
            }
            return result;
        });
    }

    /** Проверяет, какими ванильными инструментами блок добывается эффективно. */
    private static String effectiveTools(BlockState state) {
        List<String> names = new ArrayList<>();
        for (int i = 0; i < TOOL_SAMPLES.length; i++) {
            ItemStack tool = new ItemStack(TOOL_SAMPLES[i]);
            if (tool.isSuitableFor(state)) {
                names.add(Text.translatable(TOOL_KEYS[i]).getString());
            }
        }
        return String.join(", ", names);
    }

    private static String formatNumber(float value) {
        if (value == Math.rint(value) && Math.abs(value) < Integer.MAX_VALUE) {
            return Integer.toString((int) value);
        }
        return String.format(Locale.ROOT, "%.1f", value);
    }
}
