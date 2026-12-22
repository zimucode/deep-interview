package com.deepinterview.skilltree.service;

/**
 * 知识树不存在或当前用户无权访问。
 */
public class SkillTreeNotFoundException extends RuntimeException {

    public SkillTreeNotFoundException(String message) {
        super(message);
    }
}
