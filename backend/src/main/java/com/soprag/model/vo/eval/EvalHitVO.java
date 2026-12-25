package com.soprag.model.vo.eval;

import lombok.Data;

import java.io.Serializable;

@Data
public class EvalHitVO implements Serializable {

    private Integer rank;

    private String documentCode;

    private String sectionNo;

    private String content;

    private static final long serialVersionUID = 1L;
}
