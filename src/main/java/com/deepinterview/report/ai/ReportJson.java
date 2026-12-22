package com.deepinterview.report.ai;

import java.util.ArrayList;
import java.util.List;

/**
 * 报告模型输出 JSON 的提取与修复工具。
 *
 * <p>提取：兼容 ```json 代码块与前后的说明文字，取出第一个 JSON 对象。
 *
 * <p>修复：模型输出可能因为超出 max_tokens 上限而被截断（例如 improvements 数组只写了一半），
 * 此时直接解析必然失败。修复的做法是丢掉没写完的末尾元素、保留已经写完的部分，
 * 补齐缺失的括号，让服务端仍能拿到可校验的报告内容。
 */
public final class ReportJson {

    private ReportJson() {
    }

    /**
     * 取出文本中的第一个 JSON 对象。
     *
     * <p>对象完整时返回该对象；被截断时返回从第一个 '{' 到文本末尾的片段，
     * 交给 {@link #repairTruncatedJson(String)} 抢救。
     */
    public static String extractJson(String text) {
        String value = stripFence(text);
        if (value == null) {
            return null;
        }
        int start = value.indexOf('{');
        if (start < 0) {
            return null;
        }
        int end = findObjectEnd(value, start);
        return end >= 0 ? value.substring(start, end + 1) : value.substring(start);
    }

    /**
     * 修复被截断的 JSON 片段。
     *
     * <p>扫描出层级结构，定位「最深的、至少含一个完整元素的容器」，
     * 截断到该容器最后一个完整元素之后，再按层级补齐缺失的括号。
     * 写了一半的元素（字符串没闭合、对象没配平）会被丢弃。
     *
     * @param text 待修复的片段（应当以 '{' 开头）
     * @return 可被 JSON 解析器接受的文本；连一个完整元素都没有时返回 null
     */
    public static String repairTruncatedJson(String text) {
        if (text == null) {
            return null;
        }
        String value = text.strip();
        if (!value.startsWith("{")) {
            return null;
        }
        List<Frame> stack = new ArrayList<>();
        stack.add(new Frame('{'));
        int length = value.length();
        int index = 1;
        while (index < length) {
            char current = value.charAt(index);
            if (current == '"') {
                int end = findStringEnd(value, index);
                if (end < 0) {
                    // 字符串没闭合：这一段当作没写完，交给修复逻辑丢弃。
                    break;
                }
                if (!isKeyAt(value, end + 1)) {
                    top(stack).lastCompleteEnd = end + 1;
                }
                index = end + 1;
                continue;
            }
            if (current == '{' || current == '[') {
                stack.add(new Frame(current));
                index++;
                continue;
            }
            if (current == '}' || current == ']') {
                if (stack.size() == 1) {
                    // 顶层对象已经闭合，JSON 本身是完整的。
                    return value.substring(0, index + 1);
                }
                stack.remove(stack.size() - 1);
                top(stack).lastCompleteEnd = index + 1;
                index++;
                continue;
            }
            if (current == ',') {
                index++;
                continue;
            }
            int tokenEnd = index;
            while (tokenEnd < length) {
                char token = value.charAt(tokenEnd);
                if (token == ',' || token == '}' || token == ']' || Character.isWhitespace(token)) {
                    break;
                }
                tokenEnd++;
            }
            if (tokenEnd == index) {
                index++;
                continue;
            }
            top(stack).lastCompleteEnd = tokenEnd;
            index = tokenEnd;
        }

        // 找到最深的、至少有一个完整元素的容器。
        int target = -1;
        for (int depth = stack.size() - 1; depth >= 0; depth--) {
            if (stack.get(depth).lastCompleteEnd >= 0) {
                target = depth;
                break;
            }
        }
        if (target < 0) {
            return null;
        }
        int cut = stack.get(target).lastCompleteEnd;
        StringBuilder result = new StringBuilder(value.substring(0, cut));
        for (int depth = target; depth >= 0; depth--) {
            result.append(stack.get(depth).open == '{' ? '}' : ']');
        }
        return result.toString();
    }

    /**
     * 去掉 Markdown 代码块包裹，并去掉首尾空白。
     */
    private static String stripFence(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        String value = text.strip();
        if (!value.startsWith("```")) {
            return value;
        }
        int firstNewline = value.indexOf('\n');
        if (firstNewline < 0) {
            return value;
        }
        String body = value.substring(firstNewline + 1);
        int lastFence = body.lastIndexOf("```");
        if (lastFence >= 0) {
            body = body.substring(0, lastFence);
        }
        return body.strip();
    }

    /**
     * 找到与 start 处 '{' 配对的 '}'；没配平返回 -1。
     */
    private static int findObjectEnd(String value, int start) {
        int depth = 0;
        int index = start;
        int length = value.length();
        while (index < length) {
            char current = value.charAt(index);
            if (current == '"') {
                int end = findStringEnd(value, index);
                if (end < 0) {
                    return -1;
                }
                index = end + 1;
                continue;
            }
            if (current == '{' || current == '[') {
                depth++;
            } else if (current == '}' || current == ']') {
                depth--;
                if (depth == 0) {
                    return index;
                }
            }
            index++;
        }
        return -1;
    }

    /**
     * 找到从 start（指向起始引号）开始的字符串的结束引号位置；没闭合返回 -1。
     */
    private static int findStringEnd(String value, int start) {
        int index = start + 1;
        int length = value.length();
        while (index < length) {
            char current = value.charAt(index);
            if (current == '\\') {
                index += 2;
                continue;
            }
            if (current == '"') {
                return index;
            }
            index++;
        }
        return -1;
    }

    /**
     * 判断结束引号之后是不是冒号：是则是对象的键，不是则是一个字符串值。
     */
    private static boolean isKeyAt(String value, int afterQuote) {
        int index = afterQuote;
        int length = value.length();
        while (index < length && Character.isWhitespace(value.charAt(index))) {
            index++;
        }
        return index < length && value.charAt(index) == ':';
    }

    private static Frame top(List<Frame> stack) {
        return stack.get(stack.size() - 1);
    }

    /**
     * 扫描过程中的一层容器。
     *
     * @param open            开括号
     * @param lastCompleteEnd 该层最后一个完整元素结束后的位置（不含）；-1 表示还没有完整元素
     */
    private static final class Frame {

        private final char open;

        private int lastCompleteEnd = -1;

        private Frame(char open) {
            this.open = open;
        }
    }
}
