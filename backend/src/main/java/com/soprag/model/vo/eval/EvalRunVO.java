package com.soprag.model.vo.eval;

import lombok.Data;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

@Data
public class EvalRunVO implements Serializable {

    private Long id;

    private String status;

    private Integer total;

    private Integer finished;

    private Integer hitCount;

    private Double recallAt5;

    private Double denseRecallAt5;

    private Double sparseRecallAt5;

    private Double processRecall;

    private Double identifierRecall;

    private Double colloquialRecall;

    private Double denseIdentifierRecall;

    private String message;

    private Date createTime;

    private Date finishTime;

    private List<EvalItemResultVO> items = new ArrayList<>();

    private static final long serialVersionUID = 1L;
}
