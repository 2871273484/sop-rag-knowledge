package com.soprag.parse;

import org.apache.commons.lang3.StringUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

public final class OcrTextCleaner {

    private static final Pattern SENTENCE_END = Pattern.compile(".*[。！？；;.!?：:]$");
    private static final Pattern NUMBER_WITH_O = Pattern.compile("(?<=\\d)[Oo]|[Oo](?=\\d)");

    private OcrTextCleaner() {
    }

    public static String clean(String raw) {
        if (StringUtils.isBlank(raw)) {
            return "";
        }
        String text = raw.replace("\r\n", "\n").replace('\r', '\n');
        text = text.replace('℃', '℃')
                .replace("°C", "℃")
                .replace("◦C", "℃")
                .replace("oC", "℃")
                .replace("．", ".")
                .replace("＋", "+")
                .replace("－", "-");
        text = NUMBER_WITH_O.matcher(text).replaceAll("0");
        String[] lines = text.split("\n");
        List<String> merged = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        for (String line : lines) {
            String value = ParseCleaner.normalize(line);
            if (ParseCleaner.isNoiseLine(value)) {
                flush(merged, current);
                continue;
            }
            if (current.isEmpty()) {
                current.append(value);
                continue;
            }
            if (!SENTENCE_END.matcher(current).matches() && !looksLikeHeading(value)) {
                current.append(value);
            } else {
                flush(merged, current);
                current.append(value);
            }
        }
        flush(merged, current);
        return String.join("\n", merged);
    }

    private static boolean looksLikeHeading(String text) {
        return text.matches("^\\d+(\\.\\d+)*\\s+.*") || text.matches("^[一二三四五六七八九十]+[、.].*");
    }

    private static void flush(List<String> merged, StringBuilder current) {
        if (!current.isEmpty()) {
            merged.add(current.toString());
            current.setLength(0);
        }
    }
}
