package com.soprag.service;

import com.soprag.model.vo.parse.ParsedDocumentVO;
import org.springframework.web.multipart.MultipartFile;

public interface DocumentParseService {

    ParsedDocumentVO parse(MultipartFile file);
}
