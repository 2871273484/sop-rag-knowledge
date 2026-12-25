package com.soprag.model.vo.eval;

import lombok.Data;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

@Data
public class EvalItemResultVO implements Serializable {

    private Long caseId;

    private String code;

    private String question;

    private String category;

    private String documentCode;

    private String goldSnippet;

    private boolean hit;

    private boolean denseHit;

    private boolean sparseHit;

    private List<EvalHitVO> topHits = new ArrayList<>();

    private static final long serialVersionUID = 1L;
}
