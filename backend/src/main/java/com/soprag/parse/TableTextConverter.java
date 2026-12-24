package com.soprag.parse;

import org.apache.commons.lang3.StringUtils;

import java.util.ArrayList;
import java.util.List;

public final class TableTextConverter {

    private TableTextConverter() {
    }

    public static List<String> cleanCells(List<String> cells) {
        List<String> cleaned = new ArrayList<>();
        if (cells == null) {
            return cleaned;
        }
        for (String cell : cells) {
            cleaned.add(ParseCleaner.normalize(cell));
        }
        return cleaned;
    }

    public static boolean isHeaderRow(List<String> cells) {
        if (cells == null || cells.isEmpty()) {
            return false;
        }
        String joined = String.join("", cells);
        return joined.contains("参数名")
                || joined.contains("标准值")
                || (cells.size() >= 2 && "项目".equals(cells.get(0)) && "内容".equals(cells.get(1)))
                || (cells.size() >= 2 && "岗位".equals(cells.get(0)))
                || (cells.size() >= 2 && "版本".equals(cells.get(0)) && joined.contains("修订"));
    }

    public static String toSentence(List<String> headers, List<String> cells) {
        List<String> cleanHeaders = cleanCells(headers);
        List<String> cleanCells = cleanCells(cells);
        if (cleanCells.isEmpty()) {
            return "";
        }
        if (cleanHeaders.size() == 2 && "项目".equals(cleanHeaders.get(0)) && cleanCells.size() >= 2) {
            return cleanCells.get(0) + "：" + cleanCells.get(1);
        }
        int size = Math.max(cleanHeaders.size(), cleanCells.size());
        List<String> parts = new ArrayList<>();
        for (int i = 0; i < size; i++) {
            String header = i < cleanHeaders.size() && StringUtils.isNotBlank(cleanHeaders.get(i))
                    ? cleanHeaders.get(i)
                    : "列" + (i + 1);
            String value = i < cleanCells.size() ? cleanCells.get(i) : "";
            if (StringUtils.isBlank(value)) {
                continue;
            }
            parts.add(header + "：" + value);
        }
        return String.join("，", parts);
    }
}
