package com.deepinterview.storage;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 本地文件存储：文件保存到可配置的根目录（默认项目根目录下的 uploads/）。
 *
 * <p>所有存储键都由服务端随机生成，这里仍会校验路径不越出根目录，防止路径穿越。
 */
@Component
public class LocalFileStorage {

    private final Path root;

    public LocalFileStorage(@Value("${app.storage.dir:uploads}") String storageDir) {
        this.root = Paths.get(storageDir).toAbsolutePath().normalize();
    }

    public void store(String storageKey, byte[] content) throws IOException {
        Path target = resolve(storageKey);
        Path parent = target.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Files.write(target, content, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
    }

    public Optional<byte[]> read(String storageKey) {
        Path target = resolve(storageKey);
        if (!Files.isRegularFile(target)) {
            return Optional.empty();
        }
        try {
            return Optional.of(Files.readAllBytes(target));
        } catch (IOException e) {
            throw new StorageException("读取文件失败", e);
        }
    }

    public boolean delete(String storageKey) {
        try {
            return Files.deleteIfExists(resolve(storageKey));
        } catch (IOException e) {
            throw new StorageException("删除文件失败", e);
        }
    }

    private Path resolve(String storageKey) {
        if (storageKey == null || storageKey.isBlank()) {
            throw new IllegalArgumentException("存储键不能为空");
        }
        Path target = root.resolve(storageKey).normalize();
        if (!target.startsWith(root)) {
            throw new IllegalArgumentException("非法的存储路径");
        }
        return target;
    }
}
