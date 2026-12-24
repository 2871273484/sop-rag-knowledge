package com.soprag.model.vo;

import lombok.Data;

import java.io.Serializable;

@Data
public class VectorizeResultVO implements Serializable {

    private Long documentId;

    private String documentCode;

    private String vectorStatus;

    private Integer parentCount;

    private Integer childCount;

    private Integer chunkCount;
}
