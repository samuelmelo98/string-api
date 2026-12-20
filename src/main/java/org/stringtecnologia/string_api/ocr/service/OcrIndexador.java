package org.stringtecnologia.string_api.ocr.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.stringtecnologia.string_api.ocr.config.OcrPolitica;
import org.stringtecnologia.string_api.ocr.model.*;
import org.stringtecnologia.string_api.ocr.repository.*;
import java.time.Instant;
import java.util.*;

/** Controle persistido do ciclo e da tentativa. Transações sem I/O externo. */
@Service
public class OcrIndexador {
    private final OcrImagemRepository imagens;
    private final OcrCodigoRepository codigos;
    private final OcrEventos eventos;
    private final OcrPolitica politica;
    public OcrIndexador(OcrImagemRepository imagens, OcrCodigoRepository codigos,
                        OcrEventos eventos, OcrPolitica politica) {
        this.imagens = imagens;
        this.codigos = codigos;
        this.eventos = eventos;
        this.politica = politica;
    }
    public record Trabalho(Long id, long ciclo, int tentativa, String storageKey) {}

    @Transactional
    public Optional<Trabalho> iniciar(OcrOutbox evento) {
        var imagem = imagens.buscarParaAtualizacao(evento.getImagemId()).orElse(null);
        if (imagem == null || imagem.ciclo != evento.getCiclo()) return Optional.empty();
        int numero = evento.getNumeroTentativa();
        if (numero <= 0 || imagem.status == OcrStatus.PROCESSADO || imagem.status == OcrStatus.ERRO) {
            return Optional.empty();
        }
        // Redelivery da mesma tentativa após crash/rebalance. Não executar novamente a mesma tentativa.
        if (imagem.status == OcrStatus.PROCESSANDO && imagem.tentativa == numero) {
            finalizarFalha(imagem, "Tentativa interrompida antes de confirmar o offset Kafka");
            return Optional.empty();
        }
        if (imagem.status != OcrStatus.PENDENTE || imagem.tentativa != numero - 1) {
            return Optional.empty();
        }
        if (numero > politica.processamentoMax()) {
            imagem.status = OcrStatus.ERRO;
            imagem.erro = "Limite de tentativas OCR atingido";
            eventos.statusAlterado(imagem.id);
            return Optional.empty();
        }
        imagem.status = OcrStatus.PROCESSANDO;
        imagem.tentativa = numero;
        eventos.statusAlterado(imagem.id);
        return Optional.of(new Trabalho(imagem.id, imagem.ciclo, numero, imagem.storageKey));
    }

    @Transactional
    public void sucesso(Trabalho trabalho, List<OcrExtractor.Achado> achados) {
        var imagem = imagens.buscarParaAtualizacao(trabalho.id()).orElseThrow();
        if (!atual(imagem, trabalho)) return; // resultado tardio de ciclo/tentativa anterior
        codigos.deleteByImagemId(imagem.id);
        codigos.flush();
        Set<String> vistos = new HashSet<>();
        for (var a : achados) {
            if (a == null || a.valor() == null || a.valor().length() > 255) continue;
            String n = OcrNormalizer.normalizar(a.valor());
            if (n.length() < 3 || n.length() > 255 || !vistos.add(n)) continue;
            codigos.save(new OcrCodigo(imagem, a.valor(), n, a.origem()));
        }
        imagem.status = OcrStatus.PROCESSADO;
        imagem.processadoEm = Instant.now();
        imagem.erro = null;
        eventos.statusAlterado(imagem.id);
    }

    @Transactional
    public void falha(Trabalho trabalho, Exception erro) {
        var imagem = imagens.buscarParaAtualizacao(trabalho.id()).orElseThrow();
        if (!atual(imagem, trabalho)) return;
        String mensagem = erro.getClass().getSimpleName() + ": " + erro.getMessage();
        finalizarFalha(imagem, mensagem);
    }

    private boolean atual(OcrImagem imagem, Trabalho trabalho) {
        return imagem.ciclo == trabalho.ciclo() && imagem.tentativa == trabalho.tentativa()
               && imagem.status == OcrStatus.PROCESSANDO;
    }
    private void finalizarFalha(OcrImagem imagem, String erro) {
        imagem.erro = erro.substring(0, Math.min(500, erro.length()));
        imagem.processadoEm = null;
        if (imagem.tentativa >= politica.processamentoMax()) {
            imagem.status = OcrStatus.ERRO;
            eventos.statusAlterado(imagem.id);
            return;
        }
        imagem.status = OcrStatus.PENDENTE;
        // Novo evento e alteração do estado na mesma transação; espera persistida.
        eventos.criar(imagem, imagem.tentativa + 1,
                      Instant.now().plus(politica.processamentoDelay()));
    }
}
