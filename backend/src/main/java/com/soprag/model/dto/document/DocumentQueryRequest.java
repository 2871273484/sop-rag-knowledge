package com.soprag.model.dto.document;

import com.soprag.common.PageRequest;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.io.Serializable;

@EqualsAndHashCode(callSuper = true)
@Data
public class DocumentQueryRequest extends PageRequest implements Serializable {

    private String keyword;

    private String fileType;

    private static final long serialVersionUID = 1L;
}
