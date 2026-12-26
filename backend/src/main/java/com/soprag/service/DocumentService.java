package com.soprag.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.IService;
import com.soprag.model.dto.document.DocumentQueryRequest;
import com.soprag.model.entity.Document;
import com.soprag.model.entity.User;
import com.soprag.model.vo.DocumentVO;
import com.soprag.model.vo.parse.ParsedDocumentVO;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;

public interface DocumentService extends IService<Document> {

    ParsedDocumentVO parseAndSave(MultipartFile file, User loginUser);

    ParsedDocumentVO parseAndSaveFile(File file, String originalName, User loginUser);

    ParsedDocumentVO replaceFromFile(long documentId, File file, String originalName, User loginUser);

    ParsedDocumentVO getParsedDocument(long id);

    ParsedDocumentVO getParsedDocument(long id, User loginUser);

    Page<DocumentVO> listDocumentByPage(DocumentQueryRequest queryRequest);

    Page<DocumentVO> listDocumentByPage(DocumentQueryRequest queryRequest, User loginUser);

    boolean deleteDocument(long id);

    void updateAcl(long id, java.util.List<String> jobRoles);
}
