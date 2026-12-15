package com.deepinterview.user.domain;

import java.time.LocalDateTime;

/**
 * 本地用户，使用邮箱作为登录账号。
 */
public record AppUser(
        Long id,
        String email,
        String passwordHash,
        String displayName,
        String bio,
        String avatarFileKey,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {
}
