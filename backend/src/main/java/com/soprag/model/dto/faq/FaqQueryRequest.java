package com.soprag.model.dto.faq;

import com.soprag.common.PageRequest;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.io.Serializable;

@EqualsAndHashCode(callSuper = true)
@Data
public class FaqQueryRequest extends PageRequest implements Serializable {

    private String keyword;

    private static final long serialVersionUID = 1L;
}
