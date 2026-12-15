package com.deepinterview.user.service;

/**
 * 头像文件超过大小限制。
 */
public class AvatarTooLargeException extends RuntimeException {

    public AvatarTooLargeException(String message) {
        super(message);
    }
}
