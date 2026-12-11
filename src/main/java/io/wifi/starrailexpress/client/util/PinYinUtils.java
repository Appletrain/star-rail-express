// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.util;

import com.github.promeg.pinyinhelper.Pinyin;
import net.minecraft.util.StringUtil;

import java.util.Locale;

public class PinYinUtils {
    static {
        Pinyin.init(null);
    }

    public static String toSearchablePinyin(String text) {
        if (text == null || text.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder(text.length() * 3);
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (Pinyin.isChinese(c)) {
                String pinyin = Pinyin.toPinyin(c);
                if (pinyin != null && !pinyin.isEmpty()) {
                    sb.append(pinyin.toLowerCase(Locale.ROOT));
                }
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    /**
     * Extracts lowercase Pinyin first-letter initials for Chinese characters while keeping
     * ASCII letters/digits lowercased (e.g. {@code "阴谋家"} -> {@code "ymj"}, {@code "记录员A"} -> {@code "jlya"}).
     */
    public static String toPinyinInitials(String text) {
        if (text == null || text.isEmpty()) {
            return "";
        }
        String clean = StringUtil.stripColor(text);
        StringBuilder sb = new StringBuilder(clean.length());
        for (int i = 0; i < clean.length(); i++) {
            char c = clean.charAt(i);
            if (Pinyin.isChinese(c)) {
                String pinyin = Pinyin.toPinyin(c);
                if (pinyin != null && !pinyin.isEmpty()) {
                    sb.append(Character.toLowerCase(pinyin.charAt(0)));
                }
            } else if (!Character.isWhitespace(c)) {
                sb.append(Character.toLowerCase(c));
            }
        }
        return sb.toString();
    }

    /**
     * Returns {@code true} when {@code search} matches {@code pattern} via raw substring,
     * full Pinyin substring, or Pinyin first-letter initials (case-insensitive).
     */
    public static boolean contains(String pattern, String search) {
        if (search == null || pattern == null) {
            return false;
        }
        String q = StringUtil.stripColor(pattern).trim().toLowerCase(Locale.ROOT);
        if (q.isEmpty()) {
            return true;
        }
        String clean = StringUtil.stripColor(search);
        if (clean.toLowerCase(Locale.ROOT).contains(q)) {
            return true;
        }
        String full = toSearchablePinyin(clean).toLowerCase(Locale.ROOT);
        if (full.contains(q)) {
            return true;
        }
        String compactFull = stripSpaces(full);
        if (compactFull.contains(q)) {
            return true;
        }
        return toPinyinInitials(clean).contains(q);
    }

    /**
     * Null-safe filter helper for UI search fields: empty/blank query matches all candidates;
     * non-empty query checks all provided candidate strings (display name, identifier, notes).
     */
    public static boolean matches(String query, String... candidates) {
        if (query == null || query.trim().isEmpty()) {
            return true;
        }
        if (candidates == null) {
            return false;
        }
        for (String candidate : candidates) {
            if (candidate != null && !candidate.isEmpty() && contains(query, candidate)) {
                return true;
            }
        }
        return false;
    }

    private static String stripSpaces(String s) {
        if (s.indexOf(' ') < 0) {
            return s;
        }
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (!Character.isWhitespace(c)) {
                sb.append(c);
            }
        }
        return sb.toString();
    }
}
