package com.soprag.rag;

import lombok.Data;

@Data
public class FaqHit {

    private Long id;

    private String code;

    private String question;

    private String answer;

    private String documentCode;

    private double score;
}
