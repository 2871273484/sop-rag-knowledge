package com.soprag.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.soprag.common.ErrorCode;
import com.soprag.constant.JobRoleConstant;
import com.soprag.constant.UserConstant;
import com.soprag.exception.BusinessException;
import com.soprag.mapper.DocumentJobRoleMapper;
import com.soprag.mapper.DocumentMapper;
import com.soprag.model.entity.Document;
import com.soprag.model.entity.DocumentJobRole;
import com.soprag.model.entity.User;
import com.soprag.service.DocumentPermissionService;
import jakarta.annotation.Resource;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class DocumentPermissionServiceImpl implements DocumentPermissionService {

    private static final Set<String> OPERATION_CODES = Set.of(
            "SOP-WB-003", "SOP-DA-004", "SOP-DC-002", "SOP-MK-001", "SOP-UF-002",
            "SOP-ET-001", "SOP-MD-005", "SOP-JS-003", "SOP-FT-006"
    );

    @Resource
    private DocumentJobRoleMapper documentJobRoleMapper;

    @Resource
    private DocumentMapper documentMapper;

    @Override
    public boolean isAdmin(User user) {
        if (user == null) {
            return false;
        }
        String role = user.getUserRole();
        return UserConstant.ADMIN_ROLE.equals(role) || "1".equals(role);
    }

    @Override
    public List<Long> listVisibleDocumentIds(User user) {
        if (isAdmin(user)) {
            return null;
        }
        String jobRole = JobRoleConstant.normalize(user == null ? null : user.getJobRole());
        if (jobRole == null) {
            return List.of();
        }
        return documentJobRoleMapper.selectList(new LambdaQueryWrapper<DocumentJobRole>()
                        .eq(DocumentJobRole::getJobRole, jobRole))
                .stream()
                .map(DocumentJobRole::getDocumentId)
                .distinct()
                .toList();
    }

    @Override
    public Set<String> listVisibleDocumentCodes(User user) {
        if (isAdmin(user)) {
            return null;
        }
        List<Long> ids = listVisibleDocumentIds(user);
        if (ids.isEmpty()) {
            return Set.of();
        }
        return documentMapper.selectBatchIds(ids).stream()
                .map(Document::getDocumentCode)
                .filter(StringUtils::isNotBlank)
                .map(code -> code.trim().toUpperCase(Locale.ROOT))
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    @Override
    public boolean canAccess(User user, long documentId) {
        if (isAdmin(user)) {
            return true;
        }
        List<Long> ids = listVisibleDocumentIds(user);
        return ids.contains(documentId);
    }

    @Override
    public boolean canAccessCode(User user, String documentCode) {
        if (isAdmin(user)) {
            return true;
        }
        if (StringUtils.isBlank(documentCode)) {
            return false;
        }
        Set<String> codes = listVisibleDocumentCodes(user);
        return codes.contains(documentCode.trim().toUpperCase(Locale.ROOT));
    }

    @Override
    public List<String> listJobRoles(long documentId) {
        return documentJobRoleMapper.selectList(new LambdaQueryWrapper<DocumentJobRole>()
                        .eq(DocumentJobRole::getDocumentId, documentId)
                        .orderByAsc(DocumentJobRole::getJobRole))
                .stream()
                .map(DocumentJobRole::getJobRole)
                .toList();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void replaceJobRoles(long documentId, List<String> jobRoles) {
        Document document = documentMapper.selectById(documentId);
        if (document == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND_ERROR, "文档不存在");
        }
        LinkedHashSet<String> normalized = new LinkedHashSet<>();
        if (jobRoles != null) {
            for (String jobRole : jobRoles) {
                String value = JobRoleConstant.normalize(jobRole);
                if (value == null) {
                    throw new BusinessException(ErrorCode.PARAMS_ERROR, "岗位无效");
                }
                normalized.add(value);
            }
        }
        documentJobRoleMapper.delete(new LambdaQueryWrapper<DocumentJobRole>()
                .eq(DocumentJobRole::getDocumentId, documentId));
        Date now = new Date();
        for (String jobRole : normalized) {
            DocumentJobRole row = new DocumentJobRole();
            row.setDocumentId(documentId);
            row.setJobRole(jobRole);
            row.setCreateTime(now);
            documentJobRoleMapper.insert(row);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void grantDefaultRoles(long documentId, String documentCode, boolean newDocument) {
        Long count = documentJobRoleMapper.selectCount(new LambdaQueryWrapper<DocumentJobRole>()
                .eq(DocumentJobRole::getDocumentId, documentId));
        if (count != null && count > 0) {
            return;
        }
        replaceJobRoles(documentId, defaultRoles(documentCode, newDocument));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void ensureDefaultAcl() {
        List<Document> documents = documentMapper.selectList(new LambdaQueryWrapper<Document>()
                .select(Document::getId, Document::getDocumentCode));
        for (Document document : documents) {
            grantDefaultRoles(document.getId(), document.getDocumentCode(), false);
        }
    }

    @Override
    public void deleteByDocumentId(long documentId) {
        documentJobRoleMapper.delete(new LambdaQueryWrapper<DocumentJobRole>()
                .eq(DocumentJobRole::getDocumentId, documentId));
    }

    private List<String> defaultRoles(String documentCode, boolean newDocument) {
        if (newDocument) {
            return new ArrayList<>(JobRoleConstant.ALL);
        }
        String code = documentCode == null ? "" : documentCode.trim().toUpperCase(Locale.ROOT);
        if ("SOP-RC-001".equals(code)) {
            return List.of(JobRoleConstant.PROCESS, JobRoleConstant.EQUIPMENT);
        }
        if (OPERATION_CODES.contains(code)) {
            return List.of(JobRoleConstant.OPERATOR, JobRoleConstant.PROCESS);
        }
        return new ArrayList<>(JobRoleConstant.ALL);
    }
}
