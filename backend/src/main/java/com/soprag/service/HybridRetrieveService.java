package com.soprag.service;

import com.soprag.model.vo.retrieve.RetrieveResultVO;

import java.util.List;

public interface HybridRetrieveService {

    RetrieveResultVO retrieve(String query);

    RetrieveResultVO retrieve(String query, List<Long> documentIds);
}
