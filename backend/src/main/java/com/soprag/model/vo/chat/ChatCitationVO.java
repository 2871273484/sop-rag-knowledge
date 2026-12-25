package com.soprag.model.vo.chat;

import lombok.Data;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

@Data
public class ChatCitationVO implements Serializable {

    private int index;

    private Long chunkId;

    private Long documentId;

    private String documentCode;

    private String documentTitle;

    private String version;

    private String fileName;

    private String sectionNo;

    private Integer pageNo;

    private String content;

    private String parentContent;

    private Double rerankScore;

    private boolean cited;

    private boolean verified;

    private boolean numberMatched = true;

    private String warning;

    private List<String> sources = new ArrayList<>();

    private static final long serialVersionUID = 1L;
}
