package org.stringtecnologia.string_api.ocr.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import java.time.Duration;

/** Limites de tentativas do workflow, independentes dos retries internos do Kafka. */
@Component
public record OcrPolitica(int processamentoMax, Duration processamentoDelay,
                          int publicacaoMax, Duration publicacaoDelay) {
    @Autowired
    public OcrPolitica(
            @Value("${ocr.processing.retry.max-attempts:3}") int processamentoMax,
            @Value("${ocr.processing.retry.delay-ms:60000}") long processamentoDelayMs,
            @Value("${ocr.outbox.retry.max-attempts:3}") int publicacaoMax,
            @Value("${ocr.outbox.retry.delay-ms:60000}") long publicacaoDelayMs) {
        this(validarMax(processamentoMax), validarDelay(processamentoDelayMs),
             validarMax(publicacaoMax), validarDelay(publicacaoDelayMs));
    }
    private static int validarMax(int valor) {
        if (valor < 1 || valor > 3) throw new IllegalArgumentException("OCR: tentativas devem estar entre 1 e 3");
        return valor;
    }
    private static Duration validarDelay(long valor) {
        if (valor < 1000) throw new IllegalArgumentException("OCR: intervalo minimo de 1000 ms");
        return Duration.ofMillis(valor);
    }
}
