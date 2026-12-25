package com.soprag.model.vo.chat;

import com.soprag.model.vo.retrieve.RetrieveHitVO;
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

    private List<ChatStepVO> steps = new ArrayList<>();

    private List<RetrieveHitVO> citations = new ArrayList<>();

    private static final long serialVersionUID = 1L;
}
