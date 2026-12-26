package com.soprag.model.vo;

import lombok.Data;

import java.io.Serializable;
import java.util.Date;

@Data
public class FaqVO implements Serializable {

    private Long id;

    private String code;

    private String question;

    private String answer;

    private String documentCode;

    private Boolean embedded;

    private Date createTime;

    private Date updateTime;

    private static final long serialVersionUID = 1L;
}
