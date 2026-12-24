package com.soprag.parse;

import java.awt.image.BufferedImage;

public interface OcrClient {

    boolean available();

    String recognize(BufferedImage image);
}
