// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.util;
import com.github.promeg.pinyinhelper.Pinyin;
public class PinYinUtils {
    static { Pinyin.init(null); }
    public static String toSearchablePinyin(String text) {
        if (text == null || text.isEmpty())
            return "";
        StringBuilder sb = new StringBuilder();
        for (char c : text.toCharArray()) {
            if (Pinyin.isChinese(c)) {
                String pinyin = Pinyin.toPinyin(c);
                sb.append(pinyin.toLowerCase());
            } else { sb.append(c); }
        }
        String result = sb.toString();
        return result;
    }
    public static boolean contains(String pattern, String search) {
        if (search == null || pattern == null)
            return false;
        String st = toSearchablePinyin(search).toLowerCase();
        if (st.toLowerCase().contains(pattern)) {
            return true;
        } else { return false; }
    }
}
