package com.soprag.model.dto.eval;

import com.soprag.common.PageRequest;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.io.Serializable;

@EqualsAndHashCode(callSuper = true)
@Data
public class EvalCaseQueryRequest extends PageRequest implements Serializable {

    private String keyword;

    private String category;

    private static final long serialVersionUID = 1L;
}
