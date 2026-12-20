package org.stringtecnologia.string_api.ocr.kafka;

import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import org.stringtecnologia.string_api.ocr.service.OcrOutboxPublicacaoService.Envio;
import java.util.concurrent.TimeUnit;

@Component
public class OcrKafkaProducer {
    private final KafkaTemplate<String, String> kafkaTemplate;
    public OcrKafkaProducer(KafkaTemplate<String, String> kafkaTemplate) {
        this.kafkaTemplate = kafkaTemplate;
    }
    /** Invocado apenas no executor OCR, fora de transação e da thread HTTP. */
    public void publicar(Envio envio) throws Exception {
        kafkaTemplate.send(envio.topico(), envio.imagemId().toString(), "v2:" + envio.id())
                     .get(35, TimeUnit.SECONDS);
    }
}
