package com.deepinterview.document;

/**
 * 简历文件的来源类型。
 */
public enum SourceType {

    PDF("pdf", "application/pdf"),
    DOCX("docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document"),
    TEXT("txt", "text/plain");

    private final String extension;
    private final String contentType;

    SourceType(String extension, String contentType) {
        this.extension = extension;
        this.contentType = contentType;
    }

    public String extension() {
        return extension;
    }

    public String contentType() {
        return contentType;
    }

    public static SourceType fromFileName(String fileName) {
        String lower = fileName == null ? "" : fileName.toLowerCase(java.util.Locale.ROOT);
        int dot = lower.lastIndexOf('.');
        String ext = dot < 0 ? "" : lower.substring(dot + 1);
        for (SourceType type : values()) {
            if (type.extension.equals(ext)) {
                return type;
            }
        }
        return null;
    }
}
