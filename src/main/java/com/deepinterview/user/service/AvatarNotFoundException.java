package com.deepinterview.user.service;

/**
 * 头像不存在、已被更换或文件已丢失。
 */
public class AvatarNotFoundException extends RuntimeException {

    public AvatarNotFoundException(String message) {
        super(message);
    }
}
