package com.soprag.parse;

import com.soprag.model.vo.parse.ParsedBlockVO;
import com.soprag.model.vo.parse.ParsedDocumentVO;
import org.apache.commons.lang3.StringUtils;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class ParsedDocumentFactory {

    private static final Pattern CODE = Pattern.compile("SOP-[A-Z]{2}-\\d{3}");
    private static final Pattern VERSION = Pattern.compile("20\\d{2}v\\d+");
    private static final Pattern SECTION = Pattern.compile("^(\\d+(?:\\.\\d+)*)");

    private ParsedDocumentFactory() {
    }

    public static ParsedBlockVO block(String type, Integer level, Integer pageNo, String text) {
        ParsedBlockVO block = new ParsedBlockVO();
        block.setType(type);
        block.setLevel(level);
        block.setPageNo(pageNo);
        block.setText(text);
        Matcher matcher = SECTION.matcher(StringUtils.defaultString(text));
        if (matcher.find()) {
            block.setSectionNo(matcher.group(1));
        }
        return block;
    }

    public static void fillMetadata(ParsedDocumentVO document) {
        StringBuilder joined = new StringBuilder();
        for (ParsedBlockVO block : document.getBlocks()) {
            if (StringUtils.isNotBlank(block.getText())) {
                joined.append(block.getText()).append('\n');
            }
        }
        String text = joined.toString();
        Matcher codeMatcher = CODE.matcher(text);
        if (codeMatcher.find()) {
            document.getMetadata().put("documentCode", codeMatcher.group());
        }
        Matcher versionMatcher = VERSION.matcher(text);
        if (versionMatcher.find()) {
            document.getMetadata().put("version", versionMatcher.group());
        }
        for (ParsedBlockVO block : document.getBlocks()) {
            String value = block.getText();
            if (value != null && value.startsWith("文件名称：")) {
                document.getMetadata().put("title", value.substring("文件名称：".length()).trim());
            }
            if (value != null && value.startsWith("文件编号：") && !document.getMetadata().containsKey("documentCode")) {
                document.getMetadata().put("documentCode", value.substring("文件编号：".length()).trim());
            }
            if (value != null && value.startsWith("版本：") && !document.getMetadata().containsKey("version")) {
                document.getMetadata().put("version", value.substring("版本：".length()).trim());
            }
        }
        document.setPlainText(text.trim());
    }
}
