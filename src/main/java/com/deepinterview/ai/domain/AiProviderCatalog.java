package com.deepinterview.ai.domain;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 个人模型接入的预置供应商目录（服务端唯一数据源）。
 *
 * <p>前端常量与此保持一致。MIMO / CUSTOM 没有默认 Base URL，必须由用户填写。
 */
public final class AiProviderCatalog {

    private static final List<Provider> PROVIDERS = List.of(
            new Provider("DEEPSEEK", "DeepSeek", "https://api.deepseek.com"),
            new Provider("QWEN", "Qwen（阿里百炼）", "https://dashscope.aliyuncs.com/compatible-mode/v1"),
            new Provider("OPENAI", "OpenAI", "https://api.openai.com/v1"),
            new Provider("KIMI", "Kimi（月之暗面）", "https://api.moonshot.cn/v1"),
            new Provider("GLM", "智谱 GLM", "https://open.bigmodel.cn/api/paas/v4"),
            new Provider("MINIMAX", "MiniMax", "https://api.minimaxi.com/v1"),
            new Provider("MIMO", "小米 MiMo", ""),
            new Provider("CUSTOM", "自定义提供商", ""));

    private static final Map<String, Provider> BY_CODE;

    static {
        Map<String, Provider> map = new LinkedHashMap<>();
        for (Provider provider : PROVIDERS) {
            map.put(provider.code(), provider);
        }
        BY_CODE = Map.copyOf(map);
    }

    private AiProviderCatalog() {
    }

    /**
     * 全部预置供应商，顺序与前端卡片墙一致。
     */
    public static List<Provider> all() {
        return PROVIDERS;
    }

    /**
     * 按 provider code 查找（忽略大小写与首尾空白）；非法编码返回 null。
     */
    public static Provider find(String code) {
        if (code == null) {
            return null;
        }
        return BY_CODE.get(code.trim().toUpperCase(Locale.ROOT));
    }

    /**
     * 供应商目录项。
     *
     * @param code           稳定编码
     * @param displayName    中文展示名
     * @param defaultBaseUrl 默认接口地址；为空表示必须由用户填写
     */
    public record Provider(String code, String displayName, String defaultBaseUrl) {
    }
}
