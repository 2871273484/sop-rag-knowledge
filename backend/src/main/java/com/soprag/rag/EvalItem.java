package com.soprag.rag;

import lombok.Data;

@Data
public class EvalItem {

    private int index;

    private boolean relevant;

    private String reason;
}
