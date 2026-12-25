package com.soprag.service;

import com.soprag.rag.FaqHit;

public interface FaqService {

    void ensureReady();

    FaqHit findBest(String question);
}
