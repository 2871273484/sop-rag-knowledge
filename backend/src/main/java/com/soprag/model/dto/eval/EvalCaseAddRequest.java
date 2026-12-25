package com.soprag.model.dto.eval;

import lombok.Data;

import java.io.Serializable;

@Data
public class EvalCaseAddRequest implements Serializable {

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
