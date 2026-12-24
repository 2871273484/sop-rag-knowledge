package com.soprag.parse;

import org.apache.commons.lang3.StringUtils;

import java.util.regex.Pattern;

public final class ParseCleaner {

    private static final Pattern PAGE_NO = Pattern.compile("^第\\s*\\d+\\s*页$");
    private static final Pattern WATERMARK = Pattern.compile(".*(版本号水印|受控状态|禁止带入真实产线).*");
    private static final Pattern HEADER_LINE = Pattern.compile("^SOP-[A-Z]{2}-\\d{3}\\s*\\|.*");
    private static final Pattern FOOTER_LINE = Pattern.compile("^封装一厂工艺文件.*第\\s*\\d+\\s*页$");

    private ParseCleaner() {
    }

    public static String normalize(String text) {
        if (text == null) {
            return "";
        }
        return text.replace('\u00A0', ' ')
                .replace('\u3000', ' ')
                .replaceAll("[ \\t\\x0B\\f\\r]+", " ")
                .trim();
    }

    public static boolean isBlank(String text) {
        return StringUtils.isBlank(normalize(text));
    }

    public static boolean isNoiseLine(String text) {
        String value = normalize(text);
        if (value.isEmpty()) {
            return true;
        }
        return PAGE_NO.matcher(value).matches()
                || WATERMARK.matcher(value).matches()
                || HEADER_LINE.matcher(value).matches()
                || FOOTER_LINE.matcher(value).matches();
    }
}
