package com.soprag.rag;

import com.soprag.model.vo.chat.ChatCitationVO;
import com.soprag.model.vo.retrieve.RetrieveHitVO;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 模型负责指认依据，后端负责编号映射、白名单校验和参数数值比对。
 */
public final class CitationSupport {

    private static final Pattern BRACKET_INDEX = Pattern.compile("\\[(\\d+)]");
    private static final Pattern FRAGMENT_INDEX = Pattern.compile("片段\\s*(\\d+)");
    private static final Pattern PROCESS_NUMBER = Pattern.compile(
            "\\d+(?:\\.\\d+)?(?:\\s*[±+\\-]\\s*\\d+(?:\\.\\d+)?)?\\s*(?:℃|°C|%|MPa|kPa|Pa|rpm|mm|μm|um|秒|分钟)"
                    + "|\\d+(?:\\.\\d+)?\\s*[±]\\s*\\d+(?:\\.\\d+)?"
    );

    private CitationSupport() {
    }

    public static List<ChatCitationVO> bind(List<RetrieveHitVO> hits, String answer) {
        List<RetrieveHitVO> source = hits == null ? List.of() : hits;
        Set<Integer> cited = extractIndexes(answer, source.size());
        List<ChatCitationVO> citations = new ArrayList<>();
        for (int i = 0; i < source.size(); i++) {
            RetrieveHitVO hit = source.get(i);
            ChatCitationVO citation = new ChatCitationVO();
            citation.setIndex(i + 1);
            citation.setChunkId(hit.getChunkId());
            citation.setDocumentId(hit.getDocumentId());
            citation.setDocumentCode(hit.getDocumentCode());
            citation.setDocumentTitle(hit.getDocumentTitle());
            citation.setVersion(hit.getVersion());
            citation.setFileName(hit.getFileName());
            citation.setSectionNo(hit.getSectionNo());
            citation.setPageNo(hit.getPageNo());
            citation.setContent(hit.getContent());
            citation.setParentContent(hit.getParentContent());
            citation.setRerankScore(hit.getRerankScore());
            citation.setSources(hit.getSources() == null ? new ArrayList<>() : new ArrayList<>(hit.getSources()));
            boolean referenced = cited.contains(i + 1);
            citation.setCited(referenced);
            citation.setVerified(referenced);
            citations.add(citation);
        }
        applyNumberCheck(answer, citations);
        return citations;
    }

    public static String warning(String answer, List<ChatCitationVO> citations, List<Integer> invalidIndexes) {
        List<String> notes = new ArrayList<>();
        if (invalidIndexes != null && !invalidIndexes.isEmpty()) {
            notes.add("答案引用了本次召回之外的编号 " + invalidIndexes + "，这些引用已去掉，请核对原文。");
        }
        boolean anyCited = citations != null && citations.stream().anyMatch(ChatCitationVO::isCited);
        if (!anyCited && citations != null && !citations.isEmpty()) {
            notes.add("答案没有标出可核对的片段编号，请直接查看下方召回原文。");
        }
        if (citations != null) {
            for (ChatCitationVO citation : citations) {
                if (!citation.isNumberMatched()) {
                    notes.add("片段[" + citation.getIndex() + "] 的参数数值未能在原文中核对，请以 SOP 原文为准。");
                }
            }
        }
        if (notes.isEmpty()) {
            return null;
        }
        return String.join(" ", notes);
    }

    public static List<Integer> invalidIndexes(String answer, int hitCount) {
        Set<Integer> mentioned = extractRawIndexes(answer);
        List<Integer> invalid = new ArrayList<>();
        for (Integer index : mentioned) {
            if (index < 1 || index > hitCount) {
                invalid.add(index);
            }
        }
        return invalid;
    }

    public static Set<Integer> extractIndexes(String answer, int hitCount) {
        Set<Integer> valid = new LinkedHashSet<>();
        for (Integer index : extractRawIndexes(answer)) {
            if (index >= 1 && index <= hitCount) {
                valid.add(index);
            }
        }
        return valid;
    }

    private static Set<Integer> extractRawIndexes(String answer) {
        Set<Integer> indexes = new LinkedHashSet<>();
        if (answer == null || answer.isBlank()) {
            return indexes;
        }
        Matcher bracket = BRACKET_INDEX.matcher(answer);
        while (bracket.find()) {
            indexes.add(Integer.parseInt(bracket.group(1)));
        }
        Matcher fragment = FRAGMENT_INDEX.matcher(answer);
        while (fragment.find()) {
            indexes.add(Integer.parseInt(fragment.group(1)));
        }
        return indexes;
    }

    private static void applyNumberCheck(String answer, List<ChatCitationVO> citations) {
        if (answer == null || answer.isBlank() || citations == null || citations.isEmpty()) {
            return;
        }
        Set<String> numbers = extractNumbers(answer);
        if (numbers.isEmpty()) {
            return;
        }
        List<ChatCitationVO> targets = citations.stream().filter(ChatCitationVO::isCited).toList();
        if (targets.isEmpty()) {
            targets = citations;
        }
        for (String number : numbers) {
            boolean found = false;
            for (ChatCitationVO citation : targets) {
                String text = safe(citation.getContent()) + " " + safe(citation.getParentContent());
                if (containsNumber(text, number)) {
                    found = true;
                    break;
                }
            }
            if (!found) {
                for (ChatCitationVO citation : targets) {
                    citation.setNumberMatched(false);
                    citation.setWarning("答案中的参数 " + number + " 未在引用原文中找到");
                }
            }
        }
    }

    private static Set<String> extractNumbers(String text) {
        Set<String> numbers = new LinkedHashSet<>();
        Matcher matcher = PROCESS_NUMBER.matcher(text);
        while (matcher.find()) {
            numbers.add(normalizeNumber(matcher.group()));
        }
        return numbers;
    }

    private static boolean containsNumber(String text, String number) {
        return normalizeNumber(text).contains(number);
    }

    private static String normalizeNumber(String text) {
        return text == null ? "" : text.replace(" ", "").replace("°C", "℃");
    }

    private static String safe(String value) {
        return value == null ? "" : value;
    }
}
