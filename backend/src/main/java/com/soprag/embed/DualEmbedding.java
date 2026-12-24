package com.soprag.embed;

import lombok.Data;

import java.util.LinkedHashMap;
import java.util.Map;

@Data
public class DualEmbedding {

    private float[] dense;

    private Map<String, Float> sparse = new LinkedHashMap<>();
}
