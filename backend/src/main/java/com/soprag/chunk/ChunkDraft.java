package com.soprag.chunk;

import lombok.Data;

@Data
public class ChunkDraft {

    private boolean parent;

    private int parentIndex = -1;

    private int chunkIndex;

    private String content;

    private String sectionNo;

    private Integer pageNo;
}
