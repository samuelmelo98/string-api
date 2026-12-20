package org.stringtecnologia.string_api.ocr.kafka;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.listener.CommonContainerStoppingErrorHandler;
import org.springframework.kafka.listener.ContainerProperties;

@Configuration
public class OcrKafkaErrorHandlerConfig {
    /** Exclusivo do OCR: não modifica a política dos outros consumidores da aplicação. */
    @Bean("ocrKafkaListenerContainerFactory")
    @SuppressWarnings("unchecked")
    public ConcurrentKafkaListenerContainerFactory<String, String> ocrKafkaListenerContainerFactory(
            ConsumerFactory<?, ?> consumerFactory) {
        var factory = new ConcurrentKafkaListenerContainerFactory<String, String>();
        factory.setConsumerFactory((ConsumerFactory<String, String>) consumerFactory);
        factory.setConcurrency(1);
        factory.getContainerProperties().setAckMode(ContainerProperties.AckMode.MANUAL_IMMEDIATE);
        // Falha inesperada (ex.: PostgreSQL indisponível): parar sem confirmar o registro.
        // As falhas normais do OCR já são persistidas e agendadas individualmente.
        factory.setCommonErrorHandler(new CommonContainerStoppingErrorHandler());
        return factory;
    }
}
