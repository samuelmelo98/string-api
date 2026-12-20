package org.stringtecnologia.string_api.ocr.kafka;

import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.event.TransactionPhase;

@Component
@ConditionalOnProperty(name = {"ocr.enabled", "ocr.kafka.enabled"}, havingValue = "true", matchIfMissing = true)
public class OcrKafkaEventListener {
    private final OcrOutboxDispatcher dispatcher;
    public OcrKafkaEventListener(OcrOutboxDispatcher dispatcher) { this.dispatcher = dispatcher; }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void publicar(OcrOutboxCriadoEvent evento) {
        dispatcher.agendar(evento.outboxId(), evento.executarEm());
    }
    @EventListener(ApplicationReadyEvent.class)
    public void recuperar() {
        dispatcher.recuperarNaInicializacao();
    }
}
