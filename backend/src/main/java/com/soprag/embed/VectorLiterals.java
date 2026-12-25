package com.soprag.embed;

public final class VectorLiterals {

    private VectorLiterals() {
    }

    public static String toDenseLiteral(float[] dense) {
        StringBuilder builder = new StringBuilder("[");
        for (int i = 0; i < dense.length; i++) {
            if (i > 0) {
                builder.append(',');
            }
            builder.append(dense[i]);
        }
        builder.append(']');
        return builder.toString();
    }
}
