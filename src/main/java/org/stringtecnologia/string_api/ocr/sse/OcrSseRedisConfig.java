package org.stringtecnologia.string_api.ocr.sse;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import java.nio.charset.StandardCharsets;

@Configuration
public class OcrSseRedisConfig {
    @Bean
    RedisMessageListenerContainer ocrSseRedisListener(RedisConnectionFactory factory,
                                                      OcrStatusPublisher publisher, OcrSseService sse) {
        var container = new RedisMessageListenerContainer();
        container.setConnectionFactory(factory);
        container.addMessageListener((message, pattern) -> {
            try { sse.notificar(Long.valueOf(new String(message.getBody(), StandardCharsets.UTF_8))); }
            catch (NumberFormatException ignored) { /* invalid notification */ }
        }, new ChannelTopic(publisher.canal()));
        return container;
    }
}
