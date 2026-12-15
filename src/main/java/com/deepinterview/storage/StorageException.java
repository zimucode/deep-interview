package com.deepinterview.storage;

/**
 * 文件存储读写出错。
 */
public class StorageException extends RuntimeException {

    public StorageException(String message, Throwable cause) {
        super(message, cause);
    }
}
