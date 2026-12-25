package com.soprag.service;

import com.soprag.model.vo.parse.ParsedDocumentVO;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;

public interface DocumentParseService {

    ParsedDocumentVO parse(MultipartFile file);

    ParsedDocumentVO parse(File file, String originalName);
}
