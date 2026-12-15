package com.deepinterview.resume.service;

/**
 * 当前用户的简历数量已达到上限。
 */
public class ResumeLimitExceededException extends RuntimeException {

    private final int limit;

    public ResumeLimitExceededException(int limit) {
        super("简历数量已达上限（" + limit + " 份），请删除不需要的版本后再创建");
        this.limit = limit;
    }

    public int getLimit() {
        return limit;
    }
}
