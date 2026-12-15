package com.deepinterview.user.domain;

/**
 * 当前登录用户的前端视图对象。
 */
public record CurrentUser(
        Long id,
        String email,
        String displayName,
        String bio,
        String avatarUrl,
        boolean usingCustomAvatar) {
}
