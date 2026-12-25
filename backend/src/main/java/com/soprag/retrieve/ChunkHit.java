package com.soprag.retrieve;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class ChunkHit {

    private Long chunkId;

    private Long documentId;

    private Long parentId;

    private String documentCode;

    private String documentTitle;

    private String version;

    private String fileName;

    private String content;

    private String parentContent;

    private String sectionNo;

    private Integer pageNo;

    private Integer denseRank;

    private Double denseScore;

    private Integer sparseRank;

    private Double sparseScore;

    private Double rrfScore;

    private Double rerankScore;

    private List<String> sources = new ArrayList<>();
}
