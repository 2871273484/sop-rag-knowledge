package com.soprag.model.dto.faq;

import lombok.Data;

import java.io.Serializable;

@Data
public class FaqAddRequest implements Serializable {

    private String code;

    private String question;

    private String answer;

    private String documentCode;

    private static final long serialVersionUID = 1L;
}
