package org.stringtecnologia.string_api.ocr.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.stringtecnologia.string_api.ocr.config.OcrPolitica;
import org.stringtecnologia.string_api.ocr.model.*;
import org.stringtecnologia.string_api.ocr.repository.*;
import java.time.Instant;
import java.time.Duration;
import java.util.UUID;

/** Somente transações curtas. Nenhuma chamada ao Kafka nesta classe. */
@Service
public class OcrOutboxPublicacaoService {
    private static final Duration PRAZO_RESERVA = Duration.ofSeconds(120);
    private final OcrOutboxRepository outbox;
    private final OcrImagemRepository imagens;
    private final OcrPolitica politica;
    private final OcrEventos eventos;
    public OcrOutboxPublicacaoService(OcrOutboxRepository outbox, OcrImagemRepository imagens,
                                       OcrPolitica politica, OcrEventos eventos) {
        this.outbox = outbox;
        this.imagens = imagens;
        this.politica = politica;
        this.eventos = eventos;
    }
    public record Envio(Long id, Long imagemId, String topico, UUID token, int tentativa) {}
    public record Decisao(Envio envio, Instant aguardarAte) {}

    @Transactional
    public Decisao reservar(Long id) {
        var evento = outbox.buscarParaAtualizacao(id).orElse(null);
        if (evento == null || evento.finalizado() || evento.getNumeroTentativa() <= 0) return new Decisao(null, null);
        Instant agora = Instant.now();
        // Outra execução ainda possui a reserva. Reavaliar uma única vez no vencimento.
        if (evento.getReservaAte() != null && evento.getReservaAte().isAfter(agora)) {
            return new Decisao(null, evento.getReservaAte());
        }
        var imagem = imagens.buscarParaAtualizacao(evento.getImagemId()).orElse(null);
        if (!aguardando(imagem, evento)) {
            // Se já foi consumido, não publicar novamente. O estado da imagem prevalece.
            evento.encerrar("Evento obsoleto ou imagem já iniciada/encerrada");
            return new Decisao(null, null);
        }
        if (evento.getProximaPublicacaoEm().isAfter(agora)) {
            return new Decisao(null, evento.getProximaPublicacaoEm());
        }
        if (evento.getTentativas() >= politica.publicacaoMax()) {
            encerrar(evento, imagem, "Limite de publicações atingido ou reserva interrompida");
            return new Decisao(null, null);
        }
        // Reserva expirada: a tentativa anterior pode ter enviado sem confirmação persistida.
        // Respeitar também o intervalo mínimo antes de nova publicação.
        if (evento.getReservaAte() != null) {
            Instant proxima = evento.getReservaAte().plus(politica.publicacaoDelay());
            evento.registrarFalha("Reserva de publicação expirada", proxima);
            if (proxima.isAfter(agora)) return new Decisao(null, proxima);
        }
        UUID token = UUID.randomUUID();
        evento.reservar(token, agora.plus(PRAZO_RESERVA));
        return new Decisao(new Envio(id, evento.getImagemId(), evento.getTopico(), token,
                                     evento.getTentativas()), null);
    }

    @Transactional
    public void confirmar(Envio envio) {
        var evento = outbox.buscarParaAtualizacao(envio.id()).orElseThrow();
        if (evento.reservadoPor(envio.token())) evento.marcarPublicado();
    }

    @Transactional
    public Instant falhar(Envio envio, String erro) {
        var evento = outbox.buscarParaAtualizacao(envio.id()).orElseThrow();
        if (!evento.reservadoPor(envio.token())) return null;
        var imagem = imagens.buscarParaAtualizacao(evento.getImagemId()).orElse(null);
        if (!aguardando(imagem, evento)) {
            evento.encerrar("Envio não confirmado, mas imagem já avançou: " + erro);
            return null;
        }
        if (evento.getTentativas() >= politica.publicacaoMax()) {
            encerrar(evento, imagem, erro);
            return null;
        }
        Instant proxima = Instant.now().plus(politica.publicacaoDelay());
        evento.registrarFalha(erro, proxima);
        return proxima;
    }

    private boolean aguardando(OcrImagem imagem, OcrOutbox evento) {
        return imagem != null && imagem.ciclo == evento.getCiclo()
                && imagem.status == OcrStatus.PENDENTE
                && imagem.tentativa == evento.getNumeroTentativa() - 1;
    }
    private void encerrar(OcrOutbox evento, OcrImagem imagem, String erro) {
        evento.encerrar(erro);
        imagem.status = OcrStatus.ERRO;
        imagem.erro = "Falha de publicação Kafka: " + erro;
        eventos.statusAlterado(imagem.id);
    }
}
