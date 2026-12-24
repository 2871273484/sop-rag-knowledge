package com.soprag.model.vo.parse;

import lombok.Data;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Data
public class ParsedDocumentVO implements Serializable {

    private Long id;

    private String fileName;

    private String fileType;

    private Integer pageCount;

    private Boolean scanned = false;

    private Boolean ocrUsed = false;

    private Integer skippedImageCount = 0;

    private Map<String, String> metadata = new LinkedHashMap<>();

    private List<String> warnings = new ArrayList<>();

    private List<ParsedBlockVO> blocks = new ArrayList<>();

    private String plainText;

    private Long fileSize;

    private Date createTime;

    private String vectorStatus;

    private Integer chunkCount;

    private Date vectorizedAt;
}
