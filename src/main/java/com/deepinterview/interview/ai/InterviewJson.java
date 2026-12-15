package com.deepinterview.interview.ai;

/**
 * 面试模型输出 JSON 的提取工具：兼容 ```json 代码块与前后说明文字。
 */
public final class InterviewJson {

    private InterviewJson() {
    }

    public static String extractJson(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        String value = text.strip();
        if (value.startsWith("```")) {
            int firstNewline = value.indexOf('\n');
            int lastFence = value.lastIndexOf("```");
            if (firstNewline > 0 && lastFence > firstNewline) {
                value = value.substring(firstNewline + 1, lastFence).strip();
            }
        }
        int start = value.indexOf('{');
        int end = value.lastIndexOf('}');
        if (start < 0 || end <= start) {
            return null;
        }
        return value.substring(start, end + 1);
    }
}
