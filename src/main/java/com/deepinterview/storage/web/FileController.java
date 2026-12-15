package com.deepinterview.storage.web;

import com.deepinterview.storage.LocalFileStorage;
import com.deepinterview.storage.domain.StoredFile;
import com.deepinterview.storage.mapper.StoredFileMapper;
import com.deepinterview.user.security.AppUserDetails;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 本人文件读取。文件不作为静态资源暴露，只能通过带鉴权的接口按 id 读取。
 */
@RestController
@RequestMapping("/api/v1/files")
public class FileController {

    private final StoredFileMapper storedFileMapper;
    private final LocalFileStorage fileStorage;

    public FileController(StoredFileMapper storedFileMapper, LocalFileStorage fileStorage) {
        this.storedFileMapper = storedFileMapper;
        this.fileStorage = fileStorage;
    }

    @GetMapping("/{id}")
    public ResponseEntity<byte[]> download(
            @AuthenticationPrincipal AppUserDetails principal,
            @PathVariable("id") Long id) {
        StoredFile storedFile = storedFileMapper.findById(id);
        // 归属校验：不属于当前用户时按「不存在」处理，避免泄露文件是否存在。
        if (storedFile == null || !principal.userId().equals(storedFile.userId())) {
            return ResponseEntity.notFound().build();
        }
        Optional<byte[]> content = fileStorage.read(storedFile.storageKey());
        if (content.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        byte[] bytes = content.get();
        return ResponseEntity.ok()
                .contentType(safeMediaType(storedFile.contentType()))
                .contentLength(bytes.length)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline()
                        .filename(storedFile.originalName(), StandardCharsets.UTF_8).build().toString())
                .header("X-Content-Type-Options", "nosniff")
                .cacheControl(CacheControl.noCache())
                .body(bytes);
    }

    private MediaType safeMediaType(String contentType) {
        if (contentType == null || contentType.isBlank()) {
            return MediaType.APPLICATION_OCTET_STREAM;
        }
        try {
            return MediaType.parseMediaType(contentType);
        } catch (IllegalArgumentException e) {
            return MediaType.APPLICATION_OCTET_STREAM;
        }
    }
}
