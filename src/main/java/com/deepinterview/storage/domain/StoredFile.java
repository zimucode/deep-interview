package com.deepinterview.storage.domain;

import java.time.LocalDateTime;

/**
 * 上传文件元数据（对应 stored_file 表）。文件内容保存在本地存储目录中。
 */
public record StoredFile(
        Long id,
        Long userId,
        String purpose,
        String originalName,
        String storageKey,
        String contentType,
        Long sizeBytes,
        String sha256,
        LocalDateTime createdAt) {
}
