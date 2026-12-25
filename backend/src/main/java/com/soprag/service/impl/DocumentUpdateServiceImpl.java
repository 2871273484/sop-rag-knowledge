package com.soprag.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.soprag.common.ErrorCode;
import com.soprag.config.DocumentUpdateProperties;
import com.soprag.config.ParseProperties;
import com.soprag.exception.BusinessException;
import com.soprag.mapper.DocumentUpdateLogMapper;
import com.soprag.model.entity.Document;
import com.soprag.model.entity.DocumentUpdateLog;
import com.soprag.model.entity.User;
import com.soprag.model.vo.DocumentInboxFileVO;
import com.soprag.model.vo.DocumentUpdateItemVO;
import com.soprag.model.vo.DocumentUpdateScanVO;
import com.soprag.model.vo.parse.ParsedDocumentVO;
import com.soprag.service.DocumentParseService;
import com.soprag.service.DocumentService;
import com.soprag.service.DocumentUpdateService;
import com.soprag.service.DocumentVectorService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

@Slf4j
@Service
public class DocumentUpdateServiceImpl implements DocumentUpdateService {

    private static final Pattern CODE = Pattern.compile("SOP-[A-Z]{2}-\\d{3}");

    @Resource
    private DocumentUpdateProperties updateProperties;

    @Resource
    private ParseProperties parseProperties;

    @Resource
    private DocumentParseService documentParseService;

    @Resource
    private DocumentService documentService;

    @Resource
    private DocumentVectorService documentVectorService;

    @Resource
    private DocumentUpdateLogMapper documentUpdateLogMapper;

    @Override
    public DocumentInboxFileVO uploadToInbox(MultipartFile file) {
        Path saved = saveToInbox(file);
        return toInboxVO(saved);
    }

    @Override
    public synchronized DocumentUpdateItemVO uploadAndApply(MultipartFile file, User loginUser) {
        Path saved = saveToInbox(file);
        return applyFile(saved, loginUser);
    }

    @Override
    public synchronized DocumentUpdateScanVO scanInbox(User loginUser) {
        Path inbox = inboxDir();
        DocumentUpdateScanVO result = new DocumentUpdateScanVO();
        result.setInboxDir(inbox.toAbsolutePath().toString());
        List<Path> files = listInboxFiles(inbox);
        result.setScanned(files.size());
        for (Path file : files) {
            DocumentUpdateItemVO item = applyFile(file, loginUser);
            result.getItems().add(item);
            switch (item.getAction()) {
                case "update" -> result.setUpdated(result.getUpdated() + 1);
                case "ingest" -> result.setIngested(result.getIngested() + 1);
                case "skip" -> result.setSkipped(result.getSkipped() + 1);
                default -> result.setFailed(result.getFailed() + 1);
            }
        }
        return result;
    }

    @Override
    public List<DocumentInboxFileVO> listInbox() {
        List<DocumentInboxFileVO> list = new ArrayList<>();
        for (Path file : listInboxFiles(inboxDir())) {
            list.add(toInboxVO(file));
        }
        return list;
    }

    @Override
    public List<DocumentUpdateLog> listRecentLogs(int limit) {
        int size = Math.max(1, Math.min(limit, 100));
        return documentUpdateLogMapper.selectList(new LambdaQueryWrapper<DocumentUpdateLog>()
                .orderByDesc(DocumentUpdateLog::getId)
                .last("LIMIT " + size));
    }

    private DocumentUpdateItemVO applyFile(Path path, User loginUser) {
        DocumentUpdateItemVO item = new DocumentUpdateItemVO();
        item.setFileName(path.getFileName().toString());
        File file = path.toFile();
        String hash;
        try {
            hash = sha256(path);
        } catch (Exception e) {
            return fail(item, null, null, null, "无法计算文件指纹");
        }
        ParsedDocumentVO parsed;
        try {
            parsed = documentParseService.parse(file, item.getFileName());
        } catch (RuntimeException e) {
            return fail(item, null, null, hash, e.getMessage());
        }
        String code = resolveCode(parsed, item.getFileName());
        item.setDocumentCode(code);
        item.setNewVersion(parsed.getMetadata() == null ? null : parsed.getMetadata().get("version"));
        if (StringUtils.isBlank(code)) {
            return fail(item, null, null, hash, "文件里没有识别到 SOP 编号");
        }
        Document existing = findLatestByCode(code);
        if (existing != null
                && hash.equals(existing.getFileHash())
                && "ready".equals(existing.getVectorStatus())) {
            item.setDocumentId(existing.getId());
            item.setOldVersion(existing.getVersion());
            item.setAction("skip");
            item.setStatus("ready");
            item.setMessage("文件未变化，跳过");
            writeLog(item, hash);
            return item;
        }
        try {
            if (existing == null) {
                ParsedDocumentVO stored = documentVectorService.ingestFile(file, item.getFileName(), loginUser);
                markStored(stored.getId(), hash, path, "首次入库完成");
                item.setDocumentId(stored.getId());
                item.setAction("ingest");
                item.setStatus("ready");
                item.setMessage("新文件已解析并写入向量");
            } else {
                item.setDocumentId(existing.getId());
                item.setOldVersion(existing.getVersion());
                markProcessing(existing.getId(), "正在替换旧向量并重新入库");
                documentVectorService.replaceAndVectorize(existing.getId(), file, item.getFileName(), loginUser);
                markStored(existing.getId(), hash, path, "更新完成");
                item.setAction("update");
                item.setStatus("ready");
                item.setMessage("已删除旧 chunk 和向量，并写入新版本");
            }
            writeLog(item, hash);
            return item;
        } catch (RuntimeException e) {
            if (existing != null) {
                markFailed(existing.getId(), e.getMessage());
            }
            log.error("SOP 更新失败告警: code={}, file={}, reason={}", code, item.getFileName(), e.getMessage());
            return fail(item, existing == null ? null : existing.getId(), existing == null ? null : existing.getVersion(), hash,
                    e.getMessage() == null ? "更新失败" : e.getMessage());
        }
    }

    private DocumentUpdateItemVO fail(DocumentUpdateItemVO item, Long documentId, String oldVersion, String hash, String message) {
        item.setDocumentId(documentId);
        item.setOldVersion(oldVersion);
        item.setAction("fail");
        item.setStatus("failed");
        item.setMessage(message);
        writeLog(item, hash);
        return item;
    }

    private void markProcessing(long documentId, String message) {
        Document document = documentService.getById(documentId);
        if (document == null) {
            return;
        }
        document.setVectorStatus("processing");
        document.setUpdateMessage(message);
        documentService.updateById(document);
    }

    private void markStored(long documentId, String hash, Path path, String message) {
        Document document = documentService.getById(documentId);
        if (document == null) {
            return;
        }
        document.setFileHash(hash);
        document.setSourcePath(path.toAbsolutePath().toString());
        document.setUpdateMessage(message);
        documentService.updateById(document);
    }

    private void markFailed(long documentId, String message) {
        Document document = documentService.getById(documentId);
        if (document == null) {
            return;
        }
        document.setVectorStatus("failed");
        document.setUpdateMessage(StringUtils.abbreviate(message, 500));
        documentService.updateById(document);
        log.error("SOP 更新失败告警: documentId={}, reason={}", documentId, message);
    }

    private void writeLog(DocumentUpdateItemVO item, String hash) {
        DocumentUpdateLog logEntity = new DocumentUpdateLog();
        logEntity.setDocumentId(item.getDocumentId());
        logEntity.setDocumentCode(item.getDocumentCode());
        logEntity.setFileName(item.getFileName());
        logEntity.setOldVersion(item.getOldVersion());
        logEntity.setNewVersion(item.getNewVersion());
        logEntity.setFileHash(hash);
        logEntity.setAction(item.getAction());
        logEntity.setStatus(item.getStatus());
        logEntity.setMessage(StringUtils.abbreviate(item.getMessage(), 1000));
        documentUpdateLogMapper.insert(logEntity);
    }

    private Document findLatestByCode(String code) {
        return documentService.getOne(new LambdaQueryWrapper<Document>()
                .eq(Document::getDocumentCode, code)
                .orderByDesc(Document::getId)
                .last("LIMIT 1"), false);
    }

    private String resolveCode(ParsedDocumentVO parsed, String fileName) {
        if (parsed.getMetadata() != null && StringUtils.isNotBlank(parsed.getMetadata().get("documentCode"))) {
            return parsed.getMetadata().get("documentCode");
        }
        Matcher matcher = CODE.matcher(StringUtils.defaultString(fileName));
        return matcher.find() ? matcher.group() : null;
    }

    private Path saveToInbox(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "请上传 SOP 文件");
        }
        String originalName = StringUtils.defaultIfBlank(file.getOriginalFilename(), "unknown");
        String suffix = suffixOf(originalName);
        if (!"docx".equals(suffix) && !"pdf".equals(suffix)) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "仅支持 Word（.docx）和 PDF 文件");
        }
        long maxBytes = parseProperties.getMaxFileSizeMb() * 1024L * 1024L;
        if (file.getSize() > maxBytes) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "文件过大，单份 SOP 请控制在 30MB 以内");
        }
        Path inbox = inboxDir();
        Path target = inbox.resolve(Path.of(originalName).getFileName().toString()).normalize();
        if (!target.startsWith(inbox)) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "文件名无效");
        }
        try {
            Files.createDirectories(inbox);
            try (InputStream inputStream = file.getInputStream()) {
                Files.copy(inputStream, target, StandardCopyOption.REPLACE_EXISTING);
            }
            return target;
        } catch (Exception e) {
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "更新文件保存失败");
        }
    }

    private Path inboxDir() {
        Path path = Path.of(updateProperties.getInboxDir());
        if (!path.isAbsolute()) {
            path = Path.of(System.getProperty("user.dir")).resolve(path).normalize();
        }
        try {
            Files.createDirectories(path);
        } catch (Exception e) {
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "无法创建更新目录");
        }
        return path;
    }

    private List<Path> listInboxFiles(Path inbox) {
        if (!Files.isDirectory(inbox)) {
            return List.of();
        }
        try (Stream<Path> stream = Files.list(inbox)) {
            return stream.filter(Files::isRegularFile)
                    .filter(path -> {
                        String name = path.getFileName().toString().toLowerCase(Locale.ROOT);
                        return name.endsWith(".docx") || name.endsWith(".pdf");
                    })
                    .sorted(Comparator.comparing(path -> path.getFileName().toString()))
                    .toList();
        } catch (Exception e) {
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "读取更新目录失败");
        }
    }

    private DocumentInboxFileVO toInboxVO(Path path) {
        DocumentInboxFileVO vo = new DocumentInboxFileVO();
        vo.setFileName(path.getFileName().toString());
        vo.setFileType(suffixOf(vo.getFileName()));
        try {
            vo.setFileSize(Files.size(path));
            vo.setLastModified(new Date(Files.getLastModifiedTime(path).toMillis()));
            vo.setFileHash(sha256(path));
        } catch (Exception e) {
            vo.setFileSize(0L);
        }
        return vo;
    }

    private String sha256(Path path) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        try (InputStream inputStream = Files.newInputStream(path)) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = inputStream.read(buffer)) >= 0) {
                digest.update(buffer, 0, read);
            }
        }
        return HexFormat.of().formatHex(digest.digest());
    }

    private String suffixOf(String fileName) {
        int index = fileName.lastIndexOf('.');
        if (index < 0 || index == fileName.length() - 1) {
            return "";
        }
        return fileName.substring(index + 1).toLowerCase(Locale.ROOT);
    }
}
