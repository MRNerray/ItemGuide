package ru.itemguide;

import net.fabricmc.api.ModInitializer;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Общая точка входа мода: регистрирует скрытые предметы-значки, которые
 * используются как иконки достижений помощника новичка (у каждого шага свой значок).
 * В творческом меню и в справочнике они не показываются.
 */
public class ItemGuideMod implements ModInitializer {
    public static final String MOD_ID = "itemguide";

    /** Идентификаторы шагов в том же порядке, что и в достижениях. */
    private static final String[] BADGE_IDS = {
            "first_log", "planks", "sticks", "crafting_table", "wooden_tool", "cobblestone",
            "stone_pickaxe", "furnace", "torch", "raw_iron", "iron_ingot", "iron_pickaxe",
            "diamond", "diamond_pickaxe"
    };

    private static final List<Item> BADGES = new ArrayList<>();

    @Override
    public void onInitialize() {
        BADGES.clear();
        for (String id : BADGE_IDS) {
            Item item = new Item(new Item.Settings().maxCount(1));
            Registry.register(Registries.ITEM, new Identifier(MOD_ID, "badge_" + id), item);
            BADGES.add(item);
        }
    }

    /** Зарегистрированные значки шагов (по порядку шагов). */
    public static List<Item> badges() {
        return Collections.unmodifiableList(BADGES);
    }
}
