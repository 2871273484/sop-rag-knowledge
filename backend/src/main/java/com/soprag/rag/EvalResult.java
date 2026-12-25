package com.soprag.rag;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class EvalResult {

    private boolean passed;

    private int relevantCount;

    private String summary;

    private List<EvalItem> items = new ArrayList<>();
}
