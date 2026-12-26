package com.soprag.model.dto.document;

import lombok.Data;

import java.io.Serializable;
import java.util.List;

@Data
public class DocumentAclRequest implements Serializable {

    private Long id;

    private List<String> jobRoles;

    private static final long serialVersionUID = 1L;
}
