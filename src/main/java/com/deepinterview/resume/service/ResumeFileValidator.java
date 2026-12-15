package com.deepinterview.resume.service;

import com.deepinterview.document.SourceType;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

/**
 * 简历文件校验：扩展名、声明的 MIME 与文件头魔数三者必须一致。
 */
@Component
public class ResumeFileValidator {

    private static final byte[] PDF_MAGIC = {'%', 'P', 'D', 'F', '-'};
    private static final byte[] ZIP_MAGIC = {'P', 'K', 0x03, 0x04};
    private static final String DOCX_MAIN_ENTRY = "word/document.xml";

    private final long maxFileSize;

    public ResumeFileValidator(@Value("${app.resume.max-file-size:5MB}") String maxFileSize) {
        this.maxFileSize = parseSize(maxFileSize);
    }

    public long maxFileSize() {
        return maxFileSize;
    }

    /**
     * 校验上传文件，返回来源类型。
     */
    public SourceType validate(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new InvalidResumeException("请选择要上传的简历文件");
        }
        if (file.getSize() > maxFileSize) {
            throw new ResumeFileTooLargeException(
                    "简历文件不能超过 " + (maxFileSize / 1024 / 1024) + "MB");
        }
        String originalName = file.getOriginalFilename();
        SourceType sourceType = SourceType.fromFileName(originalName);
        if (sourceType == null || sourceType == SourceType.TEXT) {
            throw new InvalidResumeException("仅支持 PDF 或 DOCX 格式的简历文件");
        }
        byte[] content;
        try {
            content = file.getBytes();
        } catch (IOException e) {
            throw new InvalidResumeException("读取上传文件失败，请重试");
        }
        String declaredContentType = file.getContentType();
        if (declaredContentType != null && !declaredContentType.isBlank()
                && !matchesContentType(sourceType, declaredContentType.trim())) {
            throw new InvalidResumeException("文件类型与扩展名不一致，请检查后重新上传");
        }
        verifyMagic(content, sourceType);
        return sourceType;
    }

    private void verifyMagic(byte[] content, SourceType sourceType) {
        if (sourceType == SourceType.PDF) {
            if (!startsWith(content, PDF_MAGIC)) {
                throw new InvalidResumeException("文件内容不是有效的 PDF");
            }
            return;
        }
        if (!startsWith(content, ZIP_MAGIC)) {
            throw new InvalidResumeException("文件内容不是有效的 DOCX");
        }
        if (!containsDocxMainEntry(content)) {
            throw new InvalidResumeException("文件内容不是有效的 DOCX 文档");
        }
    }

    private boolean containsDocxMainEntry(byte[] content) {
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(content))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (DOCX_MAIN_ENTRY.equals(entry.getName())) {
                    return true;
                }
            }
            return false;
        } catch (IOException e) {
            return false;
        }
    }

    private boolean matchesContentType(SourceType sourceType, String declared) {
        String normalized = declared.toLowerCase(java.util.Locale.ROOT);
        return switch (sourceType) {
            case PDF -> normalized.equals("application/pdf");
            case DOCX -> normalized.equals(SourceType.DOCX.contentType())
                    || normalized.equals("application/vnd.ms-word.document.macroenabled.12")
                    || normalized.equals("application/zip")
                    || normalized.equals("application/octet-stream");
            case TEXT -> true;
        };
    }

    private static boolean startsWith(byte[] content, byte[] magic) {
        if (content.length < magic.length) {
            return false;
        }
        for (int i = 0; i < magic.length; i++) {
            if (content[i] != magic[i]) {
                return false;
            }
        }
        return true;
    }

    private static long parseSize(String value) {
        String text = value == null ? "5MB" : value.trim().toUpperCase(java.util.Locale.ROOT);
        long multiplier = 1;
        if (text.endsWith("KB")) {
            multiplier = 1024;
        } else if (text.endsWith("MB")) {
            multiplier = 1024 * 1024;
        } else if (text.endsWith("GB")) {
            multiplier = 1024L * 1024 * 1024;
        }
        String number = text.replaceAll("[^0-9]", "");
        return number.isEmpty() ? 5L * 1024 * 1024 : Long.parseLong(number) * multiplier;
    }
}
