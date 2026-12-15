package com.deepinterview.user.service;

/**
 * 注册时邮箱已被占用。
 */
public class EmailAlreadyExistsException extends RuntimeException {

    public EmailAlreadyExistsException(String email) {
        super("该邮箱已注册：" + email);
    }
}
