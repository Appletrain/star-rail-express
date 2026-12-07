// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.util;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.contents.PlainTextContents;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
public class ComponentReplacer {
    public static Component replacePlaceholders(Component component, Map<String, String> replacements) {
        if (component == null || replacements == null || replacements.isEmpty()) { return component; }
        List<String> patterns = new ArrayList<>(replacements.keySet());
        patterns.sort((a, b) -> Integer.compare(b.length(), a.length()));
        String regex = patterns.stream().map(Pattern::quote).collect(Collectors.joining("|"));
        Pattern pattern = Pattern.compile(regex);
        return replaceRecursively(component, replacements, pattern);
    }
    private static Component replaceRecursively(Component component, Map<String, String> replacements, Pattern pattern) {
        List<Component> newSiblings = new ArrayList<>();
        for (Component sibling : component.getSiblings()) {
            newSiblings.add(replaceRecursively(sibling, replacements, pattern));
        }
        if (component.getContents() instanceof PlainTextContents plain) {
            String originalText = plain.text();
            String newText = replacePatterns(originalText, pattern, replacements);
            if (!newText.equals(originalText)) {
                MutableComponent newComp = Component.literal(newText).withStyle(component.getStyle());
                for (Component sib : newSiblings) { newComp.append(sib); }
                return newComp;
            }
        }
        MutableComponent newComp = component.copy();
        newComp.getSiblings().clear();
        newComp.getSiblings().addAll(newSiblings);
        return newComp;
    }
    private static String replacePatterns(String text, Pattern pattern, Map<String, String> replacements) {
        if (text == null || text.isEmpty()) { return text; }
        Matcher matcher = pattern.matcher(text);
        StringBuffer sb = new StringBuffer();
        while (matcher.find()) {
            String matched = matcher.group();
            String replacement = replacements.getOrDefault(matched, matched);
            matcher.appendReplacement(sb, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(sb);
        return sb.toString();
    }
}
