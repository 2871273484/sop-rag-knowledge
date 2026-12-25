package com.soprag.model.dto.eval;

import lombok.Data;

import java.io.Serializable;

@Data
public class EvalCaseUpdateRequest implements Serializable {

    private Long id;

    private String code;

    private String question;

    private String category;

    private String source;

    private String documentCode;

    private String sectionNo;

    private String goldSnippet;

    private String mustContain;

    private static final long serialVersionUID = 1L;
}
