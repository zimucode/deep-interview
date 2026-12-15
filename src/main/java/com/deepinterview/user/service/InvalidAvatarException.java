package com.deepinterview.user.service;

/**
 * 头像内容或格式不合法。
 */
public class InvalidAvatarException extends IllegalArgumentException {

    public InvalidAvatarException(String message) {
        super(message);
    }
}
