package com.soprag.model.vo.eval;

import lombok.Data;

import java.io.Serializable;
import java.util.Date;

@Data
public class EvalCaseVO implements Serializable {

    private Long id;

    private String code;

    private String question;

    private String category;

    private String source;

    private String documentCode;

    private String sectionNo;

    private String goldSnippet;

    private String mustContain;

    private Date createTime;

    private Date updateTime;

    private static final long serialVersionUID = 1L;
}
