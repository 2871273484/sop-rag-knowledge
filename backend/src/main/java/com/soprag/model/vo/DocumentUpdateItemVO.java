package com.soprag.model.vo;

import lombok.Data;

import java.io.Serializable;

@Data
public class DocumentUpdateItemVO implements Serializable {

    private Long documentId;

    private String documentCode;

    private String fileName;

    private String oldVersion;

    private String newVersion;

    private String action;

    private String status;

    private String message;

    private static final long serialVersionUID = 1L;
}
