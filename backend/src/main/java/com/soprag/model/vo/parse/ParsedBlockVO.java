package com.soprag.model.vo.parse;

import lombok.Data;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

@Data
public class ParsedBlockVO implements Serializable {

    /**
     * HEADING / PARAGRAPH / CLAUSE / TABLE_ROW
     */
    private String type;

    private Integer level;

    private Integer pageNo;

    private String sectionNo;

    private String text;

    private List<String> cells = new ArrayList<>();
}
