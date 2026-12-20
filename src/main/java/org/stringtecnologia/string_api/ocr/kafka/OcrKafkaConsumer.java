package org.stringtecnologia.string_api.ocr.kafka;

import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Component;
import org.stringtecnologia.string_api.ocr.service.OcrProcessamentoService;

@Component
@ConditionalOnProperty(name = {"ocr.enabled", "ocr.kafka.enabled"}, havingValue = "true", matchIfMissing = true)
public class OcrKafkaConsumer {
    private static final Logger log = LoggerFactory.getLogger(OcrKafkaConsumer.class);
    private final OcrProcessamentoService processamento;
    public OcrKafkaConsumer(OcrProcessamentoService processamento) { this.processamento = processamento; }

    @KafkaListener(id = "ocr-workflow", topics = "${ocr.kafka.topic}",
                   groupId = "${spring.kafka.consumer.group-id}", concurrency = "1",
                   autoStartup = "${ocr.kafka.consumer.enabled:true}",
                   containerFactory = "ocrKafkaListenerContainerFactory")
    public void consumir(ConsumerRecord<String, String> registro, Acknowledgment ack) {
        String valor = registro.value();
        if (valor != null && valor.matches("[0-9]+")) {
            // Migração v1: valores numéricos eram IDs de imagem, não de eventos.
            // SQL de migração encerra ciclos legados não finalizados para reenvio manual.
            log.warn("Mensagem OCR legada ignorada: partição={} offset={}", registro.partition(), registro.offset());
            ack.acknowledge();
            return;
        }
        if (valor == null || !valor.matches("v2:[1-9][0-9]*")) {
            throw new IllegalArgumentException("Formato de evento OCR inválido");
        }
        processamento.processarEvento(Long.valueOf(valor.substring(3)));
        // Confirma somente depois do commit de sucesso, erro final, ou nova tentativa.
        ack.acknowledge();
    }
}
