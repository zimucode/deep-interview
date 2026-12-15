package com.deepinterview.user.service;

import com.deepinterview.storage.LocalFileStorage;
import com.deepinterview.storage.StorageException;
import com.deepinterview.storage.domain.StoredFile;
import com.deepinterview.storage.mapper.StoredFileMapper;
import com.deepinterview.user.domain.AppUser;
import com.deepinterview.user.domain.CurrentUser;
import com.deepinterview.user.mapper.AppUserMapper;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Objects;
import java.util.UUID;
import javax.imageio.ImageIO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * 头像上传、读取与恢复默认头像。
 */
@Service
public class AvatarService {

    public static final long MAX_AVATAR_BYTES = 2L * 1024 * 1024;
    private static final int MAX_DIMENSION = 4096;
    private static final Logger log = LoggerFactory.getLogger(AvatarService.class);

    private final AppUserMapper appUserMapper;
    private final StoredFileMapper storedFileMapper;
    private final LocalFileStorage fileStorage;
    private final UserService userService;

    public AvatarService(AppUserMapper appUserMapper, StoredFileMapper storedFileMapper,
                         LocalFileStorage fileStorage, UserService userService) {
        this.appUserMapper = appUserMapper;
        this.storedFileMapper = storedFileMapper;
        this.fileStorage = fileStorage;
        this.userService = userService;
    }

    /**
     * 校验并保存新头像，替换旧头像。旧文件清理失败只记日志，不影响本次上传。
     */
    @Transactional
    public CurrentUser uploadAvatar(Long userId, MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new InvalidAvatarException("请选择要上传的头像图片");
        }
        if (file.getSize() > MAX_AVATAR_BYTES) {
            throw new AvatarTooLargeException("头像大小不能超过 2MB");
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw new InvalidAvatarException("读取上传文件失败");
        }
        if (bytes.length > MAX_AVATAR_BYTES) {
            throw new AvatarTooLargeException("头像大小不能超过 2MB");
        }

        String originalName = sanitizeOriginalName(file.getOriginalFilename());
        String extension = extensionOf(originalName);
        ImageFormat format = detectFormat(bytes);
        if (format == null) {
            throw new InvalidAvatarException("仅支持 PNG、JPG、WebP 格式的图片");
        }
        if (!format.matchesExtension(extension)) {
            throw new InvalidAvatarException("文件扩展名与图片实际格式不一致");
        }
        String declaredContentType = file.getContentType();
        if (declaredContentType != null && !declaredContentType.isBlank()
                && !format.contentType.equalsIgnoreCase(declaredContentType.trim())) {
            throw new InvalidAvatarException("文件类型与图片实际格式不一致");
        }
        validateDecodable(format, bytes);

        AppUser existing = appUserMapper.findById(userId);
        if (existing == null) {
            throw new AvatarNotFoundException("用户不存在");
        }

        String storageKey = "avatars/" + userId + "/" + UUID.randomUUID().toString().replace("-", "")
                + "." + format.primaryExtension;
        try {
            fileStorage.store(storageKey, bytes);
        } catch (IOException e) {
            throw new StorageException("保存头像文件失败", e);
        }

        try {
            StoredFile storedFile = new StoredFile(null, userId, "AVATAR", originalName, storageKey,
                    format.contentType, (long) bytes.length, sha256Hex(bytes), null);
            storedFileMapper.insert(storedFile);
            appUserMapper.updateAvatarFileKey(userId, storageKey);
        } catch (RuntimeException e) {
            // 数据库写入失败时清理刚刚写入的文件，避免产生孤立文件。
            try {
                fileStorage.delete(storageKey);
            } catch (Exception cleanupError) {
                log.warn("清理上传失败的头像文件出错: {}", storageKey, cleanupError);
            }
            throw e;
        }

        String oldKey = existing.avatarFileKey();
        if (oldKey != null && !oldKey.isBlank()) {
            cleanupOldAvatar(userId, oldKey);
        }
        return userService.toCurrentUser(appUserMapper.findById(userId));
    }

    /**
     * 删除自定义头像，恢复默认文字头像。
     */
    @Transactional
    public CurrentUser removeAvatar(Long userId) {
        AppUser existing = appUserMapper.findById(userId);
        if (existing == null) {
            throw new AvatarNotFoundException("用户不存在");
        }
        String oldKey = existing.avatarFileKey();
        if (oldKey == null || oldKey.isBlank()) {
            return userService.toCurrentUser(existing);
        }
        appUserMapper.updateAvatarFileKey(userId, null);
        cleanupOldAvatar(userId, oldKey);
        return userService.toCurrentUser(appUserMapper.findById(userId));
    }

    /**
     * 读取用户当前的自定义头像。传入的 version 必须与当前头像键一致，避免访问已删除或他人的头像。
     */
    @Transactional(readOnly = true)
    public AvatarResource loadAvatar(Long userId, String version) {
        AppUser user = appUserMapper.findById(userId);
        if (user == null) {
            throw new AvatarNotFoundException("用户不存在");
        }
        String currentKey = user.avatarFileKey();
        if (currentKey == null || currentKey.isBlank()) {
            throw new AvatarNotFoundException("尚未设置自定义头像");
        }
        if (version != null && !version.isBlank() && !Objects.equals(currentKey, version)) {
            throw new AvatarNotFoundException("头像不存在或已更换");
        }
        StoredFile storedFile = storedFileMapper.findByStorageKey(currentKey);
        if (storedFile == null || !Objects.equals(storedFile.userId(), userId)
                || !"AVATAR".equals(storedFile.purpose())) {
            throw new AvatarNotFoundException("头像不存在");
        }
        byte[] content = fileStorage.read(currentKey)
                .orElseThrow(() -> new AvatarNotFoundException("头像文件不存在"));
        return new AvatarResource(content, storedFile.contentType());
    }

    private void cleanupOldAvatar(Long userId, String oldKey) {
        try {
            storedFileMapper.deleteByStorageKeyAndUserId(oldKey, userId);
        } catch (Exception e) {
            log.warn("删除旧头像元数据失败: {}", oldKey, e);
        }
        try {
            fileStorage.delete(oldKey);
        } catch (Exception e) {
            log.warn("删除旧头像文件失败: {}", oldKey, e);
        }
    }

    private static void validateDecodable(ImageFormat format, byte[] bytes) {
        if (format == ImageFormat.WEBP) {
            // JDK 自带 ImageIO 不支持 WebP 解码，依赖文件头与大小限制做基础校验。
            return;
        }
        try {
            BufferedImage image = ImageIO.read(new ByteArrayInputStream(bytes));
            if (image == null || image.getWidth() <= 0 || image.getHeight() <= 0) {
                throw new InvalidAvatarException("图片内容无法解析");
            }
            if (image.getWidth() > MAX_DIMENSION || image.getHeight() > MAX_DIMENSION) {
                throw new InvalidAvatarException("图片尺寸不能超过 4096×4096");
            }
        } catch (IOException e) {
            throw new InvalidAvatarException("图片内容无法解析");
        }
    }

    private static ImageFormat detectFormat(byte[] b) {
        if (b.length >= 8 && (b[0] & 0xFF) == 0x89 && b[1] == 0x50 && b[2] == 0x4E && b[3] == 0x47
                && b[4] == 0x0D && b[5] == 0x0A && b[6] == 0x1A && b[7] == 0x0A) {
            return ImageFormat.PNG;
        }
        if (b.length >= 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF) {
            return ImageFormat.JPEG;
        }
        if (b.length >= 12 && b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F'
                && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P') {
            return ImageFormat.WEBP;
        }
        return null;
    }

    private static String extensionOf(String filename) {
        int dot = filename.lastIndexOf('.');
        if (dot < 0 || dot == filename.length() - 1) {
            return "";
        }
        return filename.substring(dot + 1).toLowerCase(java.util.Locale.ROOT);
    }

    private static String sanitizeOriginalName(String raw) {
        if (raw == null || raw.isBlank()) {
            return "avatar";
        }
        String normalized = raw.replace('\\', '/');
        int slash = normalized.lastIndexOf('/');
        String name = slash >= 0 ? normalized.substring(slash + 1) : normalized;
        name = name.replaceAll("[\\r\\n\\t\\u0000-\\u001F]", "").trim();
        if (name.isEmpty()) {
            return "avatar";
        }
        return name.length() > 255 ? name.substring(0, 255) : name;
    }

    private static String sha256Hex(byte[] bytes) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 算法不可用", e);
        }
    }

    public record AvatarResource(byte[] content, String contentType) {
    }

    private enum ImageFormat {
        PNG("png", "image/png"),
        JPEG("jpg", "image/jpeg"),
        WEBP("webp", "image/webp");

        private final String primaryExtension;
        private final String contentType;

        ImageFormat(String primaryExtension, String contentType) {
            this.primaryExtension = primaryExtension;
            this.contentType = contentType;
        }

        boolean matchesExtension(String extension) {
            if (extension == null) {
                return false;
            }
            return switch (this) {
                case PNG -> "png".equals(extension);
                case JPEG -> "jpg".equals(extension) || "jpeg".equals(extension);
                case WEBP -> "webp".equals(extension);
            };
        }
    }
}
