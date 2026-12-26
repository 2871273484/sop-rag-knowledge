package com.soprag.model.vo.chat;

import com.soprag.rag.EvalItem;
import lombok.Data;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

@Data
public class ChatAnswerVO implements Serializable {

    private String sessionId;

    private String question;

    private String answer;

    private String route;

    private String faqCode;

    private Double faqScore;

    private boolean refused;

    private int rewriteCount;

    private Boolean evalPassed;

    private Integer relevantCount;

    private String evalSummary;

    private String citationWarning;

    private List<EvalItem> evalItems = new ArrayList<>();

    private List<ChatStepVO> steps = new ArrayList<>();

    private List<ChatCitationVO> citations = new ArrayList<>();

    private String traceId;

    private String traceUrl;

    private static final long serialVersionUID = 1L;
}
