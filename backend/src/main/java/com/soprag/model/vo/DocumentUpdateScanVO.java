package com.soprag.model.vo;

import lombok.Data;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

@Data
public class DocumentUpdateScanVO implements Serializable {

    private String inboxDir;

    private int scanned;

    private int updated;

    private int ingested;

    private int skipped;

    private int failed;

    private List<DocumentUpdateItemVO> items = new ArrayList<>();

    private static final long serialVersionUID = 1L;
}
