package com.soprag.rag;

import com.soprag.model.vo.retrieve.RetrieveHitVO;
import org.apache.commons.lang3.StringUtils;

import java.util.List;
import java.util.Locale;

/**
 * recall@5 判定：TopK 里出现目标 SOP，且片段含标准关键词。
 */
public final class EvalHitMatcher {

    private EvalHitMatcher() {
    }

    public static boolean hit(String documentCode, List<String> mustContain, List<RetrieveHitVO> hits, int k) {
        if (hits == null || hits.isEmpty() || StringUtils.isBlank(documentCode)) {
            return false;
        }
        int limit = Math.min(Math.max(k, 1), hits.size());
        for (int i = 0; i < limit; i++) {
            if (matches(documentCode, mustContain, hits.get(i))) {
                return true;
            }
        }
        return false;
    }

    public static boolean matches(String documentCode, List<String> mustContain, RetrieveHitVO hit) {
        if (hit == null || StringUtils.isBlank(documentCode) || StringUtils.isBlank(hit.getDocumentCode())) {
            return false;
        }
        if (!documentCode.trim().equalsIgnoreCase(hit.getDocumentCode().trim())) {
            return false;
        }
        if (mustContain == null || mustContain.isEmpty()) {
            return true;
        }
        String haystack = normalize(join(hit.getContent(), hit.getParentContent()));
        for (String token : mustContain) {
            String needle = normalize(token);
            if (needle.isEmpty()) {
                continue;
            }
            if (!haystack.contains(needle)) {
                return false;
            }
        }
        return true;
    }

    public static String normalize(String text) {
        if (text == null) {
            return "";
        }
        return text.replace(" ", "")
                .replace("\u3000", "")
                .replace("\n", "")
                .replace("\r", "")
                .replace("\t", "")
                .toLowerCase(Locale.ROOT);
    }

    private static String join(String content, String parentContent) {
        String left = content == null ? "" : content;
        String right = parentContent == null ? "" : parentContent;
        return left + " " + right;
    }
}
