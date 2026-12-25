package ru.itemguide;

import net.minecraft.client.MinecraftClient;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.recipe.AbstractCookingRecipe;
import net.minecraft.recipe.Ingredient;
import net.minecraft.recipe.Recipe;
import net.minecraft.recipe.RecipeManager;
import net.minecraft.recipe.RecipeType;
import net.minecraft.recipe.ShapedRecipe;
import net.minecraft.recipe.ShapelessRecipe;
import net.minecraft.recipe.StonecuttingRecipe;
import net.minecraft.registry.Registries;
import net.minecraft.util.collection.DefaultedList;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Находит рецепты, в результате которых получается предмет, и раскладывает их
 * в простую структуру для отрисовки (сетка крафта или цепочка «ингредиент → результат»).
 */
public final class RecipeFacts {

    /** Тип рецепта и ключ перевода для его подписи. */
    public enum Kind {
        SHAPED("recipe.type.crafting_shaped"),
        SHAPELESS("recipe.type.crafting_shapeless"),
        SMELTING("recipe.type.smelting"),
        BLASTING("recipe.type.blasting"),
        SMOKING("recipe.type.smoking"),
        CAMPFIRE("recipe.type.campfire"),
        STONECUTTING("recipe.type.stonecutter"),
        OTHER("recipe.type.other");

        private final String labelKey;

        Kind(String labelKey) {
            this.labelKey = labelKey;
        }

        public String labelKey() {
            return labelKey;
        }

        /** Для плавки в подпись подставляется время приготовления. */
        public boolean hasCookTime() {
            return this == SMELTING || this == BLASTING || this == SMOKING || this == CAMPFIRE;
        }
    }

    /** Один рецепт в виде, готовом для отрисовки. */
    public static final class Entry {
        public final Kind kind;
        /** Размер сетки формованного крафта (для остальных типов не используется). */
        public final int width;
        public final int height;
        /**
         * Варианты ингредиента для каждой позиции.
         * У формованного крафта — по строкам (width * height, пустой список = пустая клетка),
         * у остальных типов — последовательно, слева направо.
         * Если ингредиент задан тегом (например, любые доски), вариантов несколько.
         */
        public final List<List<ItemStack>> ingredients;
        public final ItemStack output;
        /** Время приготовления в тиках (для плавки и костра). */
        public final int cookTicks;
        /** ID типа рецепта для нестандартных (modded) рецептов. */
        public final String typeName;

        Entry(Kind kind, int width, int height, List<List<ItemStack>> ingredients,
              ItemStack output, int cookTicks, String typeName) {
            this.kind = kind;
            this.width = width;
            this.height = height;
            this.ingredients = ingredients;
            this.output = output;
            this.cookTicks = cookTicks;
            this.typeName = typeName;
        }

        /** Есть ли ингредиент с несколькими вариантами (тег). */
        public boolean hasVariants() {
            for (List<ItemStack> options : ingredients) {
                if (options.size() > 1) {
                    return true;
                }
            }
            return false;
        }

        /** Сколько всего вариантов у самого «богатого» ингредиента. */
        public int maxVariants() {
            int max = 0;
            for (List<ItemStack> options : ingredients) {
                max = Math.max(max, options.size());
            }
            return max;
        }
    }

    private static RecipeManager cachedManager;
    private static final Map<Item, List<Entry>> CACHE = new HashMap<>();

    private RecipeFacts() {
    }

    /** Рецепты, которые дают указанный предмет. Результат кэшируется до смены набора рецептов. */
    public static List<Entry> forItem(MinecraftClient client, Item item) {
        if (client == null || client.world == null || item == null) {
            return Collections.emptyList();
        }
        RecipeManager manager = client.world.getRecipeManager();
        if (manager != cachedManager) {
            cachedManager = manager;
            CACHE.clear();
        }
        return CACHE.computeIfAbsent(item, target -> collect(client, manager, target));
    }

    private static List<Entry> collect(MinecraftClient client, RecipeManager manager, Item target) {
        List<Entry> result = new ArrayList<>();
        for (Recipe<?> recipe : manager.values()) {
            try {
                ItemStack output = recipe.getOutput(client.world.getRegistryManager());
                if (output == null || output.isEmpty() || !output.isOf(target)) {
                    continue;
                }
                Entry entry = toEntry(recipe, output.copy());
                if (entry != null) {
                    result.add(entry);
                }
            } catch (RuntimeException ignored) {
                // Нестандартный рецепт из мода или датапака не должен ломать справочник
            }
        }
        result.sort(Comparator.comparingInt(entry -> entry.kind.ordinal()));
        return result;
    }

    private static Entry toEntry(Recipe<?> recipe, ItemStack output) {
        RecipeType<?> type = recipe.getType();

        if (recipe instanceof ShapedRecipe shaped) {
            int w = shaped.getWidth();
            int h = shaped.getHeight();
            DefaultedList<Ingredient> source = shaped.getIngredients();
            List<List<ItemStack>> grid = new ArrayList<>(w * h);
            boolean any = false;
            for (int i = 0; i < w * h; i++) {
                List<ItemStack> options = i < source.size() ? options(source.get(i)) : Collections.emptyList();
                any |= !options.isEmpty();
                grid.add(options);
            }
            if (!any) {
                // Особая механика без ингредиентов (ремонт, растягивание карты и т. п.) — показать нечего
                return null;
            }
            return new Entry(Kind.SHAPED, w, h, grid, output, 0, null);
        }

        if (recipe instanceof ShapelessRecipe shapeless) {
            List<List<ItemStack>> list = new ArrayList<>();
            for (Ingredient ingredient : shapeless.getIngredients()) {
                List<ItemStack> options = options(ingredient);
                if (!options.isEmpty()) {
                    list.add(options);
                }
            }
            if (list.isEmpty()) {
                return null;
            }
            return new Entry(Kind.SHAPELESS, 0, 0, list, output, 0, null);
        }

        if (recipe instanceof AbstractCookingRecipe cooking) {
            Kind kind = Kind.OTHER;
            if (type == RecipeType.SMELTING) {
                kind = Kind.SMELTING;
            } else if (type == RecipeType.BLASTING) {
                kind = Kind.BLASTING;
            } else if (type == RecipeType.SMOKING) {
                kind = Kind.SMOKING;
            } else if (type == RecipeType.CAMPFIRE_COOKING) {
                kind = Kind.CAMPFIRE;
            }
            List<List<ItemStack>> list = sequential(cooking.getIngredients());
            if (list.isEmpty()) {
                return null;
            }
            return new Entry(kind, 0, 0, list, output, cooking.getCookTime(), typeName(type));
        }

        if (recipe instanceof StonecuttingRecipe cutting) {
            List<List<ItemStack>> list = sequential(cutting.getIngredients());
            if (list.isEmpty()) {
                return null;
            }
            return new Entry(Kind.STONECUTTING, 0, 0, list, output, 0, null);
        }

        // Кузнечный стол и прочие типы не отдают ингредиенты через общий API — пропускаем
        return null;
    }

    private static String typeName(RecipeType<?> type) {
        if (type == null) {
            return "?";
        }
        return Registries.RECIPE_TYPE.getId(type).toString();
    }

    private static List<List<ItemStack>> sequential(DefaultedList<Ingredient> ingredients) {
        List<List<ItemStack>> list = new ArrayList<>();
        if (ingredients != null) {
            for (Ingredient ingredient : ingredients) {
                List<ItemStack> options = options(ingredient);
                if (!options.isEmpty()) {
                    list.add(options);
                }
            }
        }
        return list;
    }

    private static List<ItemStack> options(Ingredient ingredient) {
        if (ingredient == null || ingredient.isEmpty()) {
            return Collections.emptyList();
        }
        ItemStack[] stacks = ingredient.getMatchingStacks();
        if (stacks == null || stacks.length == 0) {
            return Collections.emptyList();
        }
        List<ItemStack> list = new ArrayList<>(stacks.length);
        for (ItemStack stack : stacks) {
            if (stack != null && !stack.isEmpty()) {
                list.add(stack.copy());
            }
        }
        return list;
    }
}
