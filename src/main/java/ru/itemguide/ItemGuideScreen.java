package ru.itemguide;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Экран справочника: слева поиск и список всех предметов, справа — характеристики
 * и рецепты выбранного предмета. Правая панель прокручивается колесом мыши.
 */
public class ItemGuideScreen extends Screen {
    private static final int ROW_HEIGHT = 20;
    private static final int LIST_WIDTH = 230;
    private static final int PANEL_PADDING = 10;
    private static final int GAP = 14;

    /** Размер клетки ингредиента/результата в сетке рецепта. */
    private static final int SLOT = 18;
    private static final int SLOT_INNER = 17;
    private static final int ARROW_W = 16;
    private static final int INFO_LINE = 12;

    private static final int COLOR_PANEL = 0xD0101418;
    private static final int COLOR_PANEL_BORDER = 0xFF3A4A5A;
    private static final int COLOR_LIST_BG = 0xFF0C1014;
    private static final int COLOR_ROW_SELECTED = 0xFF2E5A88;
    private static final int COLOR_ROW_HOVER = 0x22FFFFFF;
    private static final int COLOR_TEXT = 0xFFFFFF;
    private static final int COLOR_TEXT_DIM = 0xA0A0A0;
    private static final int COLOR_INFO_TEXT = 0xFFE0E0E0;
    private static final int COLOR_SCROLL = 0xFF4A6A8A;
    private static final int COLOR_SLOT_BG = 0xFF1B2129;
    private static final int COLOR_SLOT_BORDER = 0xFF4A5A6A;
    private static final int COLOR_OUTPUT_BORDER = 0xFF7C9CB8;
    private static final int COLOR_ARROW = 0xFF8FA8BF;
    private static final int COLOR_RECIPE_LABEL = 0xFFE8C060;

    private final List<Item> allItems = new ArrayList<>();
    private final List<Item> filtered = new ArrayList<>();

    private TextFieldWidget searchField;
    private Item selected;
    private int scrollOffset;

    // Содержимое правой панели
    private List<Text> infoLines = Collections.emptyList();
    private List<RecipeFacts.Entry> recipes = Collections.emptyList();
    private List<Text> wrappedInfo = Collections.emptyList();
    private List<Text> wrappedNoRecipes = Collections.emptyList();
    private int contentHeight;
    private int infoScroll;
    private int infoMaxScroll;

    public ItemGuideScreen() {
        super(Text.translatable("screen.itemguide.title"));
    }

    @Override
    protected void init() {
        if (allItems.isEmpty()) {
            for (Item item : Registries.ITEM) {
                // Служебные значки достижений (itemguide:badge_*) в справочнике не показываем
                if (item != Items.AIR && !ItemGuideMod.MOD_ID.equals(Registries.ITEM.getId(item).getNamespace())) {
                    allItems.add(item);
                }
            }
        }

        // Готовим содержимое творческих вкладок, чтобы показать, «где встречается» предмет
        ItemFacts.refreshCreativeTabs(this.client);

        searchField = new TextFieldWidget(this.textRenderer, listX(), searchY(), LIST_WIDTH, 16,
                Text.translatable("screen.itemguide.search"));
        searchField.setMaxLength(50);
        searchField.setPlaceholder(Text.translatable("screen.itemguide.search.hint").formatted(Formatting.DARK_GRAY));
        searchField.setChangedListener(this::applyFilter);
        addDrawableChild(searchField);

        applyFilter(searchField.getText());
        rebuildContent();
    }

    // --- Геометрия окна ---

    private int panelWidth() {
        return Math.min(this.width - 16, 800);
    }

    private int panelHeight() {
        return this.height - 32;
    }

    private int panelX() {
        return (this.width - panelWidth()) / 2;
    }

    private int panelY() {
        return 16;
    }

    private int listX() {
        return panelX() + PANEL_PADDING;
    }

    private int searchY() {
        return panelY() + 24;
    }

    private int listY() {
        return searchY() + 22;
    }

    private int listHeight() {
        return panelY() + panelHeight() - PANEL_PADDING - listY();
    }

    private int infoX() {
        return listX() + LIST_WIDTH + GAP;
    }

    private int infoWidth() {
        return Math.max(60, panelX() + panelWidth() - PANEL_PADDING - infoX());
    }

    private int infoTop() {
        return listY() + 24;
    }

    private int infoBottom() {
        return panelY() + panelHeight() - PANEL_PADDING;
    }

    // --- Поиск и выбор ---

    private void applyFilter(String query) {
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        filtered.clear();
        for (Item item : allItems) {
            if (q.isEmpty() || matches(item, q)) {
                filtered.add(item);
            }
        }
        scrollOffset = 0;
        if (selected == null || !filtered.contains(selected)) {
            select(filtered.isEmpty() ? null : filtered.get(0));
        }
    }

    private void select(Item item) {
        selected = item;
        infoScroll = 0;
        if (item == null) {
            infoLines = Collections.emptyList();
            recipes = Collections.emptyList();
        } else {
            infoLines = ItemFacts.describe(item);
            recipes = RecipeFacts.forItem(this.client, item);
        }
        rebuildContent();
    }

    private static boolean matches(Item item, String q) {
        String name = new ItemStack(item).getName().getString().toLowerCase(Locale.ROOT);
        if (name.contains(q)) {
            return true;
        }
        String id = Registries.ITEM.getId(item).toString().toLowerCase(Locale.ROOT);
        return id.contains(q);
    }

    // --- Подготовка содержимого правой панели ---

    /** Пересчитывает перенос строк и высоту содержимого для текущей ширины панели. */
    private void rebuildContent() {
        int w = infoWidth();

        List<Text> wrapped = new ArrayList<>();
        for (Text line : infoLines) {
            wrapped.addAll(wrap(line, w));
        }
        wrappedInfo = wrapped;

        List<Text> none = new ArrayList<>(wrap(Text.translatable("info.recipes.none"), w));
        wrappedNoRecipes = none;

        int total = wrappedInfo.size() * INFO_LINE;
        if (selected != null) {
            if (!recipes.isEmpty()) {
                total += 6 + INFO_LINE;
                for (RecipeFacts.Entry entry : recipes) {
                    total += recipeBlockHeight(entry);
                }
            } else {
                total += 6 + wrappedNoRecipes.size() * INFO_LINE;
            }
        }
        contentHeight = total;

        int view = Math.max(1, infoBottom() - infoTop());
        infoMaxScroll = Math.max(0, contentHeight - view);
        infoScroll = Math.max(0, Math.min(infoMaxScroll, infoScroll));
    }

    private int recipeGridHeight(RecipeFacts.Entry entry) {
        switch (entry.kind) {
            case SHAPED:
                return entry.height * SLOT;
            case SHAPELESS: {
                int rows = (entry.ingredients.size() + 2) / 3;
                return Math.max(1, rows) * SLOT;
            }
            default:
                return SLOT;
        }
    }

    private int recipeBlockHeight(RecipeFacts.Entry entry) {
        return INFO_LINE + recipeGridHeight(entry) + 8;
    }

    // --- Отрисовка ---

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        this.renderBackground(context);

        int px = panelX();
        int py = panelY();
        int pw = panelWidth();
        int ph = panelHeight();

        context.fill(px, py, px + pw, py + ph, COLOR_PANEL);
        context.drawBorder(px, py, pw, ph, COLOR_PANEL_BORDER);

        context.drawTextWithShadow(this.textRenderer, this.title, px + PANEL_PADDING, py + 8, COLOR_TEXT);
        if (infoMaxScroll > 0) {
            Text hint = Text.translatable("screen.itemguide.scroll").formatted(Formatting.GRAY);
            context.drawTextWithShadow(this.textRenderer, hint,
                    px + pw - PANEL_PADDING - this.textRenderer.getWidth(hint), py + 8, COLOR_TEXT_DIM);
        }

        super.render(context, mouseX, mouseY, delta);

        drawList(context, mouseX, mouseY);
        drawInfo(context);
    }

    private void drawList(DrawContext context, int mouseX, int mouseY) {
        int x = listX();
        int y = listY();
        int w = LIST_WIDTH;
        int h = Math.max(ROW_HEIGHT, listHeight());

        context.fill(x, y, x + w, y + h, COLOR_LIST_BG);
        context.drawBorder(x, y, w, h, COLOR_PANEL_BORDER);

        int visible = Math.max(1, h / ROW_HEIGHT);
        int maxScroll = Math.max(0, filtered.size() - visible);
        scrollOffset = Math.max(0, Math.min(maxScroll, scrollOffset));

        context.enableScissor(x, y, x + w, y + h);
        for (int row = 0; row < visible; row++) {
            int index = scrollOffset + row;
            if (index >= filtered.size()) {
                break;
            }
            Item item = filtered.get(index);
            int rowY = y + row * ROW_HEIGHT;
            boolean isSelected = item == selected;
            boolean isHovered = mouseX >= x && mouseX < x + w && mouseY >= rowY && mouseY < rowY + ROW_HEIGHT;

            if (isSelected) {
                context.fill(x, rowY, x + w, rowY + ROW_HEIGHT, COLOR_ROW_SELECTED);
            } else if (isHovered) {
                context.fill(x, rowY, x + w, rowY + ROW_HEIGHT, COLOR_ROW_HOVER);
            }

            ItemStack stack = new ItemStack(item);
            context.drawItem(stack, x + 4, rowY + 2);
            String name = trimToWidth(stack.getName().getString(), w - 28);
            context.drawTextWithShadow(this.textRenderer, name, x + 24, rowY + 6, COLOR_TEXT);
        }
        context.disableScissor();

        if (maxScroll > 0) {
            int barX = x + w + 3;
            int barHeight = Math.max(16, h * visible / filtered.size());
            int barY = y + (h - barHeight) * scrollOffset / maxScroll;
            context.fill(barX, y, barX + 3, y + h, 0x40000000);
            context.fill(barX, barY, barX + 3, barY + barHeight, COLOR_SCROLL);
        }

        if (filtered.isEmpty()) {
            Text empty = Text.translatable("screen.itemguide.empty").formatted(Formatting.GRAY);
            context.drawTextWithShadow(this.textRenderer, empty, x + 8, y + 8, COLOR_TEXT_DIM);
        }

        Text found = Text.translatable("screen.itemguide.found", filtered.size()).formatted(Formatting.GRAY);
        context.drawTextWithShadow(this.textRenderer, found, x + 2, y + h + 4, COLOR_TEXT_DIM);
    }

    private void drawInfo(DrawContext context) {
        if (selected == null) {
            return;
        }

        int x = infoX();
        int y = listY();
        int w = infoWidth();

        // Шапка панели: иконка и название выбранного предмета
        ItemStack stack = new ItemStack(selected);
        context.drawItem(stack, x, y);
        context.drawTextWithShadow(this.textRenderer, trimToWidth(stack.getName().getString(), w - 24), x + 22, y + 4, COLOR_TEXT);

        int top = infoTop();
        int bottom = infoBottom();
        int view = Math.max(1, bottom - top);
        infoMaxScroll = Math.max(0, contentHeight - view);
        infoScroll = Math.max(0, Math.min(infoMaxScroll, infoScroll));

        context.enableScissor(x, top, x + w + 8, bottom);
        int cur = top - infoScroll;

        for (Text line : wrappedInfo) {
            context.drawTextWithShadow(this.textRenderer, line, x, cur, COLOR_INFO_TEXT);
            cur += INFO_LINE;
        }

        if (!recipes.isEmpty()) {
            cur += 6;
            Text header = Text.translatable("info.recipes", recipes.size()).formatted(Formatting.GOLD);
            context.drawTextWithShadow(this.textRenderer, header, x, cur, COLOR_RECIPE_LABEL);
            cur += INFO_LINE;
            for (RecipeFacts.Entry entry : recipes) {
                cur = drawRecipe(context, entry, x, cur, w);
            }
        } else {
            cur += 6;
            for (Text line : wrappedNoRecipes) {
                context.drawTextWithShadow(this.textRenderer, line, x, cur, COLOR_TEXT_DIM);
                cur += INFO_LINE;
            }
        }
        context.disableScissor();

        if (infoMaxScroll > 0) {
            int barX = x + w + 2;
            int barHeight = Math.max(16, view * view / contentHeight);
            int barY = top + (view - barHeight) * infoScroll / infoMaxScroll;
            context.fill(barX, top, barX + 3, bottom, 0x40000000);
            context.fill(barX, barY, barX + 3, barY + barHeight, COLOR_SCROLL);
        }
    }

    /** Рисует один рецепт и возвращает Y, на котором начинается следующий блок. */
    private int drawRecipe(DrawContext context, RecipeFacts.Entry entry, int x, int y, int maxWidth) {
        Text label = recipeLabel(entry);
        context.drawTextWithShadow(this.textRenderer, trimToWidth(label.getString(), maxWidth), x, y, COLOR_RECIPE_LABEL);
        int cur = y + INFO_LINE;

        int gridW;
        int gridH;
        if (entry.kind == RecipeFacts.Kind.SHAPED) {
            gridW = entry.width * SLOT;
            gridH = entry.height * SLOT;
            for (int row = 0; row < entry.height; row++) {
                for (int col = 0; col < entry.width; col++) {
                    drawSlot(context, x + col * SLOT, cur + row * SLOT, entry.ingredients.get(row * entry.width + col));
                }
            }
        } else if (entry.kind == RecipeFacts.Kind.SHAPELESS) {
            int n = entry.ingredients.size();
            int cols = Math.min(3, n);
            int rows = (n + 2) / 3;
            gridW = cols * SLOT;
            gridH = rows * SLOT;
            for (int i = 0; i < n; i++) {
                drawSlot(context, x + (i % 3) * SLOT, cur + (i / 3) * SLOT, entry.ingredients.get(i));
            }
        } else {
            int n = entry.ingredients.size();
            gridW = n * SLOT;
            gridH = SLOT;
            for (int i = 0; i < n; i++) {
                drawSlot(context, x + i * SLOT, cur, entry.ingredients.get(i));
            }
        }

        // Стрелка по вертикальному центру сетки и клетка результата справа
        int arrowX = x + gridW + 4;
        int arrowY = cur + gridH / 2 - 4;
        drawArrow(context, arrowX, arrowY);
        int outX = arrowX + ARROW_W;
        int outY = cur + (gridH - SLOT_INNER) / 2;
        drawOutputSlot(context, outX, outY, entry.output);

        if (entry.hasVariants()) {
            Text variants = Text.translatable("recipe.variants", entry.maxVariants()).formatted(Formatting.GRAY);
            int noteX = outX + SLOT_INNER + 6;
            int noteW = x + maxWidth - noteX;
            if (noteW > 20) {
                context.drawTextWithShadow(this.textRenderer, trimToWidth(variants.getString(), noteW), noteX, cur + 4, COLOR_TEXT_DIM);
            }
        }

        return cur + gridH + 8;
    }

    private void drawSlot(DrawContext context, int x, int y, List<ItemStack> options) {
        context.fill(x, y, x + SLOT_INNER, y + SLOT_INNER, COLOR_SLOT_BG);
        context.drawBorder(x, y, SLOT_INNER, SLOT_INNER, COLOR_SLOT_BORDER);
        if (options == null || options.isEmpty()) {
            return;
        }
        // Ингредиент-тег (например, любые доски): показываем варианты по очереди
        ItemStack stack = options.get((int) ((System.currentTimeMillis() / 1000L) % options.size()));
        context.drawItem(stack, x + 1, y + 1);
    }

    private void drawOutputSlot(DrawContext context, int x, int y, ItemStack output) {
        context.fill(x, y, x + SLOT_INNER, y + SLOT_INNER, COLOR_SLOT_BG);
        context.drawBorder(x, y, SLOT_INNER, SLOT_INNER, COLOR_OUTPUT_BORDER);
        // Иконку рисуем сами, а drawItemInSlot добавляет поверх неё количество стака
        context.drawItem(output, x + 1, y + 1);
        context.drawItemInSlot(this.textRenderer, output, x + 1, y + 1);
    }

    private void drawArrow(DrawContext context, int x, int y) {
        context.fill(x, y + 3, x + 9, y + 5, COLOR_ARROW);
        context.fill(x + 9, y + 1, x + 11, y + 7, COLOR_ARROW);
        context.fill(x + 11, y + 2, x + 13, y + 6, COLOR_ARROW);
        context.fill(x + 13, y + 3, x + 15, y + 5, COLOR_ARROW);
    }

    private Text recipeLabel(RecipeFacts.Entry entry) {
        if (entry.kind.hasCookTime()) {
            return Text.translatable(entry.kind.labelKey(), formatSeconds(entry.cookTicks));
        }
        if (entry.kind == RecipeFacts.Kind.OTHER) {
            return Text.translatable(entry.kind.labelKey(), entry.typeName == null ? "?" : entry.typeName);
        }
        return Text.translatable(entry.kind.labelKey());
    }

    private static String formatSeconds(int ticks) {
        float seconds = ticks / 20.0F;
        if (seconds == Math.rint(seconds)) {
            return Integer.toString((int) seconds);
        }
        return String.format(Locale.ROOT, "%.1f", seconds);
    }

    // --- Ввод ---

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        boolean handled = false;
        int x = listX();
        int y = listY();
        int w = LIST_WIDTH;
        int h = listHeight();

        if (button == 0 && mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h) {
            int row = (int) ((mouseY - y) / ROW_HEIGHT);
            int index = scrollOffset + row;
            if (index >= 0 && index < filtered.size()) {
                select(filtered.get(index));
                handled = true;
            }
        }

        boolean widgetHandled = super.mouseClicked(mouseX, mouseY, button);
        return widgetHandled || handled;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double amount) {
        boolean overInfo = selected != null
                && mouseX >= infoX() - GAP / 2
                && mouseX <= infoX() + infoWidth() + 8
                && mouseY >= listY()
                && mouseY <= panelY() + panelHeight();
        if (overInfo) {
            int delta = (int) Math.signum(amount) * 24;
            infoScroll = Math.max(0, Math.min(infoMaxScroll, infoScroll - delta));
            return true;
        }

        int visible = Math.max(1, listHeight() / ROW_HEIGHT);
        int maxScroll = Math.max(0, filtered.size() - visible);
        int delta = (int) Math.signum(amount) * 3;
        scrollOffset = Math.max(0, Math.min(maxScroll, scrollOffset - delta));
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if ((keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) && !filtered.isEmpty()) {
            select(filtered.get(0));
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    // --- Текст: обрезка и перенос по словам ---

    private String trimToWidth(String text, int maxWidth) {
        if (this.textRenderer.getWidth(text) <= maxWidth) {
            return text;
        }
        return this.textRenderer.trimToWidth(text, Math.max(0, maxWidth - this.textRenderer.getWidth("…"))) + "…";
    }

    private List<Text> wrap(Text text, int maxWidth) {
        String full = text.getString();
        List<Text> result = new ArrayList<>();
        if (full.isEmpty() || this.textRenderer.getWidth(full) <= maxWidth) {
            result.add(text);
            return result;
        }

        String[] words = full.split(" ", -1);
        StringBuilder current = new StringBuilder();
        for (String word : words) {
            String candidate = current.length() == 0 ? word : current + " " + word;
            if (this.textRenderer.getWidth(candidate) <= maxWidth) {
                current = new StringBuilder(candidate);
                continue;
            }
            if (current.length() > 0) {
                result.add(Text.literal(current.toString()).setStyle(text.getStyle()));
                current = new StringBuilder();
            }
            // Слово может быть длиннее строки — режем принудительно
            String rest = word;
            while (this.textRenderer.getWidth(rest) > maxWidth) {
                String part = this.textRenderer.trimToWidth(rest, maxWidth);
                if (part.isEmpty()) {
                    break;
                }
                result.add(Text.literal(part).setStyle(text.getStyle()));
                rest = rest.substring(part.length());
            }
            current = new StringBuilder(rest);
        }
        if (current.length() > 0) {
            result.add(Text.literal(current.toString()).setStyle(text.getStyle()));
        }
        return result;
    }
}
