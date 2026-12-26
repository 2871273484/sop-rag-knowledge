package com.soprag.service;

import com.soprag.model.entity.User;

import java.util.List;
import java.util.Set;

public interface DocumentPermissionService {

    boolean isAdmin(User user);

    /**
     * 管理员返回 null，表示不过滤；普通用户返回可见文档 ID，可能为空列表。
     */
    List<Long> listVisibleDocumentIds(User user);

    Set<String> listVisibleDocumentCodes(User user);

    boolean canAccess(User user, long documentId);

    boolean canAccessCode(User user, String documentCode);

    List<String> listJobRoles(long documentId);

    void replaceJobRoles(long documentId, List<String> jobRoles);

    void grantDefaultRoles(long documentId, String documentCode, boolean newDocument);

    void ensureDefaultAcl();

    void deleteByDocumentId(long documentId);
}
