package ru.itemguide;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Экран «Подробнее» по текущему шагу помощника новичка (клавиша F9):
 * что сделать, развёрнутая подсказка, какие предметы засчитываются и рецепты для них.
 */
public class GuideDetailScreen extends Screen {
    private static final int SLOT = 18;
    private static final int SLOT_INNER = 17;
    private static final int ARROW_W = 16;
    private static final int LINE = 11;
    private static final int MAX_RECIPES = 5;

    private static final int COLOR_PANEL = 0xD6101418;
    private static final int COLOR_PANEL_BORDER = 0xFF3A4A5A;
    private static final int COLOR_DIM = 0xA0A0A0;
    private static final int COLOR_SLOT_BG = 0xFF1B2129;
    private static final int COLOR_SLOT_BORDER = 0xFF4A5A6A;
    private static final int COLOR_OUTPUT_BORDER = 0xFF7C9CB8;
    private static final int COLOR_ARROW = 0xFF8FA8BF;
    private static final int COLOR_RECIPE_LABEL = 0xFFE8C060;
    private static final int COLOR_SCROLL = 0xFF4A6A8A;

    private boolean done;
    private BeginnerGuide.Step step;
    private int stepNumber;
    private int totalSteps;

    private List<Text> titleLines = Collections.emptyList();
    private List<Text> whatLines = Collections.emptyList();
    private List<Text> hintLines = Collections.emptyList();
    private List<Text> secWhat = Collections.emptyList();
    private List<Text> secHint = Collections.emptyList();
    private List<Text> secTargets = Collections.emptyList();
    private List<Text> secRecipe = Collections.emptyList();
    private List<Text> noRecipeLines = Collections.emptyList();
    private Text extraRecipesText;
    private List<RecipeFacts.Entry> recipes = Collections.emptyList();
    private int targetRows;
    private int contentHeight;
    private int scroll;

    public GuideDetailScreen() {
        super(Text.translatable("key.itemguide.details"));
    }

    @Override
    protected void init() {
        totalSteps = BeginnerGuide.stepCount();
        int index = BeginnerGuide.currentStep();
        done = index >= totalSteps;
        step = done ? null : BeginnerGuide.step(index);
        stepNumber = Math.min(index + 1, totalSteps);
        scroll = 0;
        rebuild();
    }

    // --- Геометрия ---

    private int panelWidth() {
        return Math.min(this.width - 20, 460);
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

    private int contentX() {
        return panelX() + 12;
    }

    private int contentWidth() {
        return panelWidth() - 24;
    }

    private int top() {
        return panelY() + 24;
    }

    private int bottom() {
        return panelY() + panelHeight() - 10;
    }

    // --- Содержимое ---

    private List<Text> wrapText(Text text, int width) {
        return new ArrayList<>(TextUtil.wrap(this.textRenderer, text, width));
    }

    private List<Text> section(String key, int width) {
        return wrapText(Text.translatable(key).formatted(Formatting.AQUA), width);
    }

    private void rebuild() {
        int w = contentWidth();
        recipes = new ArrayList<>();
        targetRows = 0;
        extraRecipesText = null;

        secWhat = section("guide.detail.what", w);
        secHint = section("guide.detail.hint", w);

        if (done) {
            titleLines = wrapText(Text.translatable("guide.done.title").formatted(Formatting.GOLD), w);
            whatLines = wrapText(Text.translatable("guide.done.desc").formatted(Formatting.WHITE), w);
            hintLines = wrapText(Text.translatable("guide.done.hint").formatted(Formatting.GRAY), w);
            secTargets = Collections.emptyList();
            secRecipe = Collections.emptyList();
            noRecipeLines = Collections.emptyList();
            contentHeight = titleLines.size() * LINE + 8
                    + secWhat.size() * LINE + 4 + whatLines.size() * LINE + 8
                    + secHint.size() * LINE + 4 + hintLines.size() * LINE;
            return;
        }

        titleLines = wrapText(Text.translatable(step.titleKey()).formatted(Formatting.GOLD), w);
        whatLines = wrapText(Text.translatable(step.descKey()).formatted(Formatting.WHITE), w);
        hintLines = wrapText(Text.translatable(step.hintKey()).formatted(Formatting.GRAY), w);
        secTargets = section("guide.detail.targets", w);
        secRecipe = section("guide.detail.recipe", w);

        int cols = Math.max(1, w / 20);
        targetRows = (step.targets.size() + cols - 1) / cols;

        List<RecipeFacts.Entry> found = new ArrayList<>();
        int extra = 0;
        for (Item target : step.targets) {
            for (RecipeFacts.Entry entry : RecipeFacts.forItem(this.client, target)) {
                if (found.size() < MAX_RECIPES) {
                    found.add(entry);
                } else {
                    extra++;
                }
            }
        }
        recipes = found;
        if (extra > 0) {
            extraRecipesText = Text.translatable("guide.detail.recipe.more", extra).formatted(Formatting.GRAY);
        }
        noRecipeLines = recipes.isEmpty() ? section("guide.detail.recipe.none", w) : Collections.emptyList();

        int h = titleLines.size() * LINE + 8;
        h += secWhat.size() * LINE + 4 + whatLines.size() * LINE + 8;
        h += secHint.size() * LINE + 4 + hintLines.size() * LINE + 8;
        h += secTargets.size() * LINE + 4 + targetRows * 20 + 8;
        h += secRecipe.size() * LINE + 4;
        if (recipes.isEmpty()) {
            h += noRecipeLines.size() * LINE;
        } else {
            for (RecipeFacts.Entry entry : recipes) {
                h += recipeBlockHeight(entry);
            }
            if (extraRecipesText != null) {
                h += LINE;
            }
        }
        contentHeight = h;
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

        MutableText header = done
                ? Text.translatable("guide.hud.title")
                : Text.translatable("guide.detail.header", stepNumber, totalSteps);
        context.drawTextWithShadow(this.textRenderer, header.formatted(Formatting.GOLD), px + 12, py + 8, 0xFFFFFF);
        Text close = Text.translatable("guide.detail.close").formatted(Formatting.GRAY);
        context.drawTextWithShadow(this.textRenderer, close, px + pw - 12 - this.textRenderer.getWidth(close), py + 8, COLOR_DIM);

        super.render(context, mouseX, mouseY, delta);

        int top = top();
        int bottom = bottom();
        int view = Math.max(1, bottom - top);
        int maxScroll = Math.max(0, contentHeight - view);
        scroll = Math.max(0, Math.min(maxScroll, scroll));

        int x = contentX();
        int w = contentWidth();
        context.enableScissor(px + 6, top, px + pw - 6, bottom);
        int cur = top - scroll;

        cur = drawLines(context, titleLines, x, cur);
        cur += 8;
        cur = drawLines(context, secWhat, x, cur);
        cur += 4;
        cur = drawLines(context, whatLines, x, cur);
        cur += 8;
        cur = drawLines(context, secHint, x, cur);
        cur += 4;
        cur = drawLines(context, hintLines, x, cur);

        if (!done) {
            cur += 8;
            cur = drawLines(context, secTargets, x, cur);
            cur += 4;
            cur = drawTargets(context, x, cur, w);
            cur += 8;
            cur = drawLines(context, secRecipe, x, cur);
            cur += 4;
            if (recipes.isEmpty()) {
                cur = drawLines(context, noRecipeLines, x, cur);
            } else {
                for (RecipeFacts.Entry entry : recipes) {
                    cur = drawRecipe(context, entry, x, cur, w);
                }
                if (extraRecipesText != null) {
                    context.drawTextWithShadow(this.textRenderer, extraRecipesText, x, cur, 0xFFFFFF);
                }
            }
        }
        context.disableScissor();

        if (maxScroll > 0) {
            int barX = px + pw - 5;
            int barHeight = Math.max(16, view * view / Math.max(1, contentHeight));
            int barY = top + (view - barHeight) * scroll / maxScroll;
            context.fill(barX, top, barX + 3, bottom, 0x40000000);
            context.fill(barX, barY, barX + 3, barY + barHeight, COLOR_SCROLL);
        }
    }

    private int drawLines(DrawContext context, List<Text> lines, int x, int y) {
        for (Text line : lines) {
            context.drawTextWithShadow(this.textRenderer, line, x, y, 0xFFFFFF);
            y += LINE;
        }
        return y;
    }

    /** Ряд иконок предметов, любой из которых завершает шаг. */
    private int drawTargets(DrawContext context, int x, int y, int w) {
        int cols = Math.max(1, w / 20);
        List<Item> targets = step.targets;
        for (int i = 0; i < targets.size(); i++) {
            int ix = x + (i % cols) * 20;
            int iy = y + (i / cols) * 20;
            context.fill(ix, iy, ix + SLOT_INNER, iy + SLOT_INNER, COLOR_SLOT_BG);
            context.drawBorder(ix, iy, SLOT_INNER, SLOT_INNER, COLOR_SLOT_BORDER);
            context.drawItem(new ItemStack(targets.get(i)), ix + 1, iy + 1);
        }
        return y + targetRows * 20;
    }

    // --- Рецепты ---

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
        return LINE + recipeGridHeight(entry) + 8;
    }

    private int drawRecipe(DrawContext context, RecipeFacts.Entry entry, int x, int y, int maxWidth) {
        Text label = recipeLabel(entry);
        context.drawTextWithShadow(this.textRenderer, trimToWidth(label.getString(), maxWidth), x, y, COLOR_RECIPE_LABEL);
        int cur = y + LINE;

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
                context.drawTextWithShadow(this.textRenderer, trimToWidth(variants.getString(), noteW), noteX, cur + 4, COLOR_DIM);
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

    private String trimToWidth(String text, int maxWidth) {
        if (this.textRenderer.getWidth(text) <= maxWidth) {
            return text;
        }
        return this.textRenderer.trimToWidth(text, Math.max(0, maxWidth - this.textRenderer.getWidth("…"))) + "…";
    }

    // --- Ввод ---

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double amount) {
        int view = Math.max(1, bottom() - top());
        int maxScroll = Math.max(0, contentHeight - view);
        scroll = Math.max(0, Math.min(maxScroll, scroll - (int) Math.signum(amount) * 24));
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_F9) {
            this.close();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }
}
