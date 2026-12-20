package org.stringtecnologia.string_api.ocr.service;

import org.springframework.stereotype.Service;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.transaction.annotation.Transactional;
import org.stringtecnologia.string_api.ocr.model.*;
import org.stringtecnologia.string_api.ocr.repository.OcrImagemRepository;
import java.time.Instant;

@Service
public class OcrCadastroPersistenciaService {
    private final OcrImagemRepository imagens;
    private final OcrEventos eventos;
    public OcrCadastroPersistenciaService(OcrImagemRepository imagens, OcrEventos eventos) {
        this.imagens = imagens;
        this.eventos = eventos;
    }
    @Transactional
    public OcrImagem salvarComEvento(OcrImagem imagem) {
        imagem.ciclo = 1;
        reiniciar(imagem);
        var salva = imagens.saveAndFlush(imagem);
        eventos.criar(salva, 1, Instant.now());
        return salva;
    }
    @Transactional
    public OcrImagem reprocessarComEvento(Long id) {
        var imagem = imagens.buscarParaAtualizacao(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Imagem OCR não encontrada"));
        if (imagem.status != OcrStatus.ERRO && imagem.status != OcrStatus.PROCESSADO) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Imagem já possui ciclo ativo: " + imagem.status);
        }
        imagem.ciclo = Math.incrementExact(imagem.ciclo);
        reiniciar(imagem);
        eventos.criar(imagem, 1, Instant.now());
        return imagem;
    }
    private void reiniciar(OcrImagem imagem) {
        imagem.status = OcrStatus.PENDENTE;
        imagem.tentativa = 0;
        imagem.erro = null;
        imagem.processadoEm = null;
    }
}
