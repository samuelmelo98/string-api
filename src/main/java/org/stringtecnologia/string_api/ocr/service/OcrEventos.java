package org.stringtecnologia.string_api.ocr.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.stringtecnologia.string_api.ocr.kafka.OcrOutboxCriadoEvent;
import org.stringtecnologia.string_api.ocr.sse.OcrStatusEvent;
import org.stringtecnologia.string_api.ocr.model.OcrImagem;
import org.stringtecnologia.string_api.ocr.model.OcrOutbox;
import org.stringtecnologia.string_api.ocr.repository.OcrOutboxRepository;
import java.time.Instant;

@Service
public class OcrEventos {
    private final OcrOutboxRepository outbox;
    private final ApplicationEventPublisher publisher;
    private final String topico;

    public OcrEventos(OcrOutboxRepository outbox, ApplicationEventPublisher publisher,
                     @Value("${ocr.kafka.topic}") String topico) {
        this.outbox = outbox;
        this.publisher = publisher;
        this.topico = topico;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void statusAlterado(Long id) {
        publisher.publishEvent(new OcrStatusEvent(id));
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void criar(OcrImagem imagem, int numero, Instant executarEm) {
        var evento = outbox.saveAndFlush(new OcrOutbox(imagem.id, imagem.ciclo, numero, topico, executarEm));
        publisher.publishEvent(new OcrOutboxCriadoEvent(evento.getId(), executarEm));
        statusAlterado(imagem.id);
    }
}
