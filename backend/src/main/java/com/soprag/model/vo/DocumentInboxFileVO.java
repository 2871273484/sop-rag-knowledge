package com.soprag.model.vo;

import lombok.Data;

import java.io.Serializable;
import java.util.Date;

@Data
public class DocumentInboxFileVO implements Serializable {

    private String fileName;

    private String fileType;

    private Long fileSize;

    private String fileHash;

    private Date lastModified;

    private static final long serialVersionUID = 1L;
}
