package com.deepinterview.user.service;

import java.util.Locale;
import com.deepinterview.user.domain.AppUser;
import com.deepinterview.user.domain.CurrentUser;
import com.deepinterview.user.mapper.AppUserMapper;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserService {

    private final AppUserMapper appUserMapper;
    private final PasswordEncoder passwordEncoder;

    public UserService(AppUserMapper appUserMapper, PasswordEncoder passwordEncoder) {
        this.appUserMapper = appUserMapper;
        this.passwordEncoder = passwordEncoder;
    }

    /**
     * 用邮箱注册本地账号。邮箱统一转为小写并去掉首尾空白。
     */
    @Transactional
    public AppUser register(String email, String rawPassword, String displayName) {
        String normalizedEmail = normalizeEmail(email);
        if (normalizedEmail == null) {
            throw new IllegalArgumentException("邮箱不能为空");
        }
        if (appUserMapper.findByEmail(normalizedEmail) != null) {
            throw new EmailAlreadyExistsException(normalizedEmail);
        }
        String passwordHash = passwordEncoder.encode(rawPassword);
        AppUser created = new AppUser(null, normalizedEmail, passwordHash,
                normalize(displayName), null, null, null, null);
        try {
            appUserMapper.insert(created);
        } catch (DuplicateKeyException e) {
            // 并发注册同一邮箱时由唯一索引兜底。
            throw new EmailAlreadyExistsException(normalizedEmail);
        }
        return appUserMapper.findByEmail(normalizedEmail);
    }

    @Transactional(readOnly = true)
    public AppUser findByEmail(String email) {
        String normalizedEmail = normalizeEmail(email);
        return normalizedEmail == null ? null : appUserMapper.findByEmail(normalizedEmail);
    }

    @Transactional(readOnly = true)
    public AppUser findById(Long id) {
        return appUserMapper.findById(id);
    }

    @Transactional
    public CurrentUser updateProfile(Long userId, String displayName, String bio) {
        AppUser existing = appUserMapper.findById(userId);
        if (existing == null) {
            return null;
        }
        AppUser updated = new AppUser(existing.id(), existing.email(), existing.passwordHash(),
                normalize(displayName), normalize(bio), existing.avatarFileKey(),
                existing.createdAt(), existing.updatedAt());
        appUserMapper.updateProfile(updated);
        return toCurrentUser(updated);
    }

    public CurrentUser toCurrentUser(AppUser user) {
        if (user == null) {
            return null;
        }
        boolean customAvatar = user.avatarFileKey() != null && !user.avatarFileKey().isBlank();
        return new CurrentUser(
                user.id(),
                user.email(),
                user.displayName(),
                user.bio(),
                customAvatar
                        // 存储键由服务端生成（avatars/{userId}/{uuid}.{ext}），只包含安全字符
                        ? "/api/v1/me/avatar?v=" + user.avatarFileKey()
                        : null,
                customAvatar);
    }

    private static String normalizeEmail(String email) {
        if (email == null) {
            return null;
        }
        String normalized = email.trim().toLowerCase(Locale.ROOT);
        return normalized.isEmpty() ? null : normalized;
    }

    private static String normalize(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
