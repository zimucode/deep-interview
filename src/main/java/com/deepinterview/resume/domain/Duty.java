package com.deepinterview.resume.domain;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import tools.jackson.core.JacksonException;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.annotation.JsonDeserialize;
import tools.jackson.databind.deser.std.StdDeserializer;

/**
 * 项目中的一条职责：短标题 + 详细说明。
 *
 * 例如 {@code title = "架构设计"}、{@code detail = "将框架拆分为 flowsvr、worker 与任务治理三个模块……"}。
 * 把标题和说明拆开存储，前端可以分别编辑、展示，面试计划也能精确引用某一条职责。
 *
 * 兼容旧版（resume.v3 及更早）的字符串职责：反序列化时若遇到字符串，
 * 会尝试按第一个冒号拆成 title / detail。
 */
@JsonInclude(JsonInclude.Include.ALWAYS)
@JsonIgnoreProperties(ignoreUnknown = true)
@JsonDeserialize(using = Duty.Deserializer.class)
public record Duty(String title, String detail) {

    public Duty {
        title = title == null ? "" : title.strip();
        detail = detail == null ? "" : detail.strip();
    }

    /**
     * 旧版字符串职责 → 结构化职责。
     * 冒号前的标题超过 16 个字符时不拆，整句都当说明。
     */
    public static Duty fromLegacy(String raw) {
        if (raw == null) {
            return new Duty("", "");
        }
        String text = raw.strip();
        int index = -1;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '：' || c == ':') {
                index = i;
                break;
            }
        }
        if (index > 0 && index <= 16) {
            return new Duty(text.substring(0, index), text.substring(index + 1));
        }
        return new Duty("", text);
    }

    public boolean isEmpty() {
        return title.isBlank() && detail.isBlank();
    }

    /**
     * 单行文本形式，方便旧逻辑或纯文本展示使用。
     */
    public String toText() {
        if (title.isBlank()) {
            return detail;
        }
        if (detail.isBlank()) {
            return title;
        }
        return title + "：" + detail;
    }

    /**
     * 同时接受对象 {title, detail} 与旧版字符串的 Jackson 反序列化器。
     */
    public static final class Deserializer extends StdDeserializer<Duty> {

        public Deserializer() {
            super(Duty.class);
        }

        @Override
        public Duty deserialize(JsonParser parser, DeserializationContext context) throws JacksonException {
            JsonToken token = parser.currentToken();
            if (token == JsonToken.VALUE_STRING) {
                return Duty.fromLegacy(parser.getString());
            }
            if (token == JsonToken.START_OBJECT) {
                String title = null;
                String detail = null;
                while (parser.nextToken() != JsonToken.END_OBJECT) {
                    String name = parser.currentName();
                    parser.nextToken();
                    if ("title".equals(name)) {
                        title = parser.getValueAsString();
                    } else if ("detail".equals(name)) {
                        detail = parser.getValueAsString();
                    } else {
                        parser.skipChildren();
                    }
                }
                return new Duty(title, detail);
            }
            return null;
        }
    }
}
