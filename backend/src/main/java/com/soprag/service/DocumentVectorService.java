package com.soprag.service;

import com.soprag.model.entity.User;
import com.soprag.model.vo.VectorizeResultVO;
import com.soprag.model.vo.parse.ParsedDocumentVO;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

public interface DocumentVectorService {

    ParsedDocumentVO ingest(MultipartFile file, User loginUser);

    VectorizeResultVO vectorize(long documentId);

    List<VectorizeResultVO> vectorizeAll();
}
