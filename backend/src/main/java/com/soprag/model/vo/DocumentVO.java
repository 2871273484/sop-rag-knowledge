package com.soprag.model.vo;

import lombok.Data;

import java.io.Serializable;
import java.util.Date;
import java.util.List;

@Data
public class DocumentVO implements Serializable {

    private Long id;

    private String fileName;

    private String fileType;

    private Long fileSize;

    private String documentCode;

    private String title;

    private String version;

    private Integer pageCount;

    private Boolean scanned;

    private Boolean ocrUsed;

    private Integer skippedImageCount;

    private Integer blockCount;

    private String vectorStatus;

    private Integer chunkCount;

    private Date vectorizedAt;

    private String fileHash;

    private String updateMessage;

    private Date createTime;

    private List<String> jobRoles;

    private static final long serialVersionUID = 1L;
}
