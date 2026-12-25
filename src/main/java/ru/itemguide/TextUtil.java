package ru.itemguide;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;

/** Перенос длинного текста по словам для HUD-панелей мода. */
final class TextUtil {
    private TextUtil() {
    }

    static List<Text> wrap(TextRenderer tr, Text text, int maxWidth) {
        String full = text.getString();
        List<Text> result = new ArrayList<>();
        if (full.isEmpty() || tr.getWidth(full) <= maxWidth) {
            result.add(text);
            return result;
        }
        String[] words = full.split(" ", -1);
        StringBuilder current = new StringBuilder();
        for (String word : words) {
            String candidate = current.length() == 0 ? word : current + " " + word;
            if (tr.getWidth(candidate) <= maxWidth) {
                current = new StringBuilder(candidate);
                continue;
            }
            if (current.length() > 0) {
                result.add(Text.literal(current.toString()).setStyle(text.getStyle()));
            }
            String rest = word;
            while (tr.getWidth(rest) > maxWidth) {
                String part = tr.trimToWidth(rest, maxWidth);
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
