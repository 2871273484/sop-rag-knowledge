package com.soprag.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.soprag.model.dto.faq.FaqAddRequest;
import com.soprag.model.dto.faq.FaqQueryRequest;
import com.soprag.model.dto.faq.FaqUpdateRequest;
import com.soprag.model.vo.FaqVO;
import com.soprag.rag.FaqHit;

public interface FaqService {

    void ensureReady();

    FaqHit findBest(String question);

    FaqHit findBest(String question, java.util.Set<String> allowedDocumentCodes);

    Page<FaqVO> listByPage(FaqQueryRequest request);

    long addFaq(FaqAddRequest request);

    boolean updateFaq(FaqUpdateRequest request);

    boolean deleteFaq(long id);
}
