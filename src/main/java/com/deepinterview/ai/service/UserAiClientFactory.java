package com.deepinterview.ai.service;

import com.deepinterview.ai.AiClient;
import com.deepinterview.ai.mapper.AiProviderRecord;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * 按用户的模型配置构造 OpenAI 兼容的 ChatClient。
 *
 * <p>缓存 key 是「配置 id + updated_at」：同一份配置复用客户端，配置编辑后
 * updated_at 变化，旧客户端不会再被命中。客户端内部带有用户 Key，只保存在内存。
 */
@Service
public class UserAiClientFactory {

    private final ConcurrentHashMap<String, AiClient> cache = new ConcurrentHashMap<>();

    private final double defaultTemperature;

    private final int defaultMaxTokens;

    public UserAiClientFactory(
            @Value("${app.ai.temperature:0.2}") double defaultTemperature,
            @Value("${app.ai.max-tokens:4096}") int defaultMaxTokens) {
        this.defaultTemperature = defaultTemperature;
        this.defaultMaxTokens = defaultMaxTokens;
    }

    /**
     * 取得或创建对应用户配置的客户端。
     *
     * @param record user_ai_provider 记录
     * @param apiKey 已解密的 API Key（只交给 ChatClient，不入缓存 key）
     */
    public AiClient create(AiProviderRecord record, String apiKey) {
        String cacheKey = record.id() + ":" + record.updatedAt();
        AiClient cached = cache.get(cacheKey);
        if (cached != null) {
            return cached;
        }
        AiClient created = build(record, apiKey);
        AiClient previous = cache.putIfAbsent(cacheKey, created);
        if (previous != null) {
            return previous;
        }
        // 同一配置更新后旧版本的客户端不再使用，清掉旧 key，避免长期保留含密钥的对象。
        String prefix = record.id() + ":";
        cache.keySet().removeIf(key -> key.startsWith(prefix) && !key.equals(cacheKey));
        return created;
    }

    /**
     * 删除配置时释放对应缓存。
     */
    public void evict(Long configId) {
        if (configId == null) {
            return;
        }
        String prefix = configId + ":";
        cache.keySet().removeIf(key -> key.startsWith(prefix));
    }

    private AiClient build(AiProviderRecord record, String apiKey) {
        OpenAiChatOptions options = OpenAiChatOptions.builder()
                .baseUrl(record.baseUrl())
                .apiKey(apiKey)
                .model(record.model())
                .temperature(defaultTemperature)
                .maxTokens(defaultMaxTokens)
                .build();
        OpenAiChatModel chatModel = OpenAiChatModel.builder().options(options).build();
        ChatClient chatClient = ChatClient.builder(chatModel).build();
        return new UserAiClient(chatClient, record.provider(), record.model(),
                defaultTemperature, defaultMaxTokens, apiKey);
    }
}
