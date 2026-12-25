package com.soprag.service;

import com.soprag.model.entity.DocumentUpdateLog;
import com.soprag.model.entity.User;
import com.soprag.model.vo.DocumentInboxFileVO;
import com.soprag.model.vo.DocumentUpdateItemVO;
import com.soprag.model.vo.DocumentUpdateScanVO;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

public interface DocumentUpdateService {

    DocumentInboxFileVO uploadToInbox(MultipartFile file);

    DocumentUpdateItemVO uploadAndApply(MultipartFile file, User loginUser);

    DocumentUpdateScanVO scanInbox(User loginUser);

    List<DocumentInboxFileVO> listInbox();

    List<DocumentUpdateLog> listRecentLogs(int limit);
}
