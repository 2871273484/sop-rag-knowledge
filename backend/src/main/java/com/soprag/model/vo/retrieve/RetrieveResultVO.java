package com.soprag.model.vo.retrieve;

import lombok.Data;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

@Data
public class RetrieveResultVO implements Serializable {

    private String query;

    private boolean rerankUsed;

    private long embedMs;

    private long denseMs;

    private long sparseMs;

    private long rrfMs;

    private long rerankMs;

    private List<RetrieveHitVO> denseHits = new ArrayList<>();

    private List<RetrieveHitVO> sparseHits = new ArrayList<>();

    private List<RetrieveHitVO> rrfHits = new ArrayList<>();

    private List<RetrieveHitVO> hits = new ArrayList<>();

    private static final long serialVersionUID = 1L;
}
