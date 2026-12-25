package com.soprag.model.vo.eval;

import lombok.Data;

import java.io.Serializable;

@Data
public class EvalSummaryVO implements Serializable {

    private long total;

    private long processCount;

    private long identifierCount;

    private long colloquialCount;

    private long engineerCount;

    private long constructedCount;

    private static final long serialVersionUID = 1L;
}
