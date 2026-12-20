package org.stringtecnologia.string_api.ocr.sse;

import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import java.util.concurrent.*;

@Component
public class OcrStatusPublisher {
    private static final Logger log = LoggerFactory.getLogger(OcrStatusPublisher.class);
    private final StringRedisTemplate redis;
    private final OcrSseService sse;
    private final String canal;
    private final ExecutorService executor = new ThreadPoolExecutor(1, 1, 0L, TimeUnit.MILLISECONDS,
            new ArrayBlockingQueue<>(512), r -> { var t = new Thread(r, "ocr-status-pub"); t.setDaemon(true); return t; });
    public OcrStatusPublisher(StringRedisTemplate redis, OcrSseService sse,
                              @Value("${ocr.kafka.topic}") String topico) {
        this.redis = redis; this.sse = sse; this.canal = "string-api:ocr:status:" + topico;
    }
    public String canal() { return canal; }
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void publicar(OcrStatusEvent evento) {
        try {
            executor.execute(() -> {
                try {
                    Long recebidos = redis.convertAndSend(canal, evento.imagemId().toString());
                    if (recebidos == null || recebidos == 0) sse.notificar(evento.imagemId());
                } catch (RuntimeException e) {
                    log.warn("Notificação Redis indisponível para imagem {}", evento.imagemId(), e);
                    sse.notificar(evento.imagemId());
                }
            });
        } catch (RejectedExecutionException e) {
            log.warn("Fila de notificações OCR cheia/encerrada; snapshot na reconexão: {}", evento.imagemId());
        }
    }
    @PreDestroy void fechar() { executor.shutdownNow(); }
}
