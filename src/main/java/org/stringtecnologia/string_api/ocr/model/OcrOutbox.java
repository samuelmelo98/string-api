package org.stringtecnologia.string_api.ocr.model;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "tb_ocr_outbox")
public class OcrOutbox {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "imagem_id", nullable = false)
    private Long imagemId;
    @Column(nullable = false, length = 150)
    private String topico;
    @Column(nullable = false)
    private long ciclo;
    @Column(name = "numero_tentativa", nullable = false)
    private int numeroTentativa;
    @Column(name = "criado_em", nullable = false)
    private Instant criadoEm = Instant.now();
    @Column(name = "publicado_em")
    private Instant publicadoEm;
    @Column(nullable = false)
    private int tentativas;
    @Column(name = "ultimo_erro", length = 1000)
    private String ultimoErro;
    @Column(name = "proxima_publicacao_em", nullable = false)
    private Instant proximaPublicacaoEm;
    @Column(name = "reserva_token")
    private UUID reservaToken;
    @Column(name = "reserva_ate")
    private Instant reservaAte;
    @Column(name = "encerrado_em")
    private Instant encerradoEm;

    protected OcrOutbox() {}

    public OcrOutbox(Long imagemId, long ciclo, int numeroTentativa,
                     String topico, Instant proximaPublicacaoEm) {
        this.imagemId = imagemId;
        this.ciclo = ciclo;
        this.numeroTentativa = numeroTentativa;
        this.topico = topico;
        this.proximaPublicacaoEm = proximaPublicacaoEm;
    }
    public Long getId() { return id; }
    public Long getImagemId() { return imagemId; }
    public String getTopico() { return topico; }
    public long getCiclo() { return ciclo; }
    public int getNumeroTentativa() { return numeroTentativa; }
    public Instant getCriadoEm() { return criadoEm; }
    public Instant getPublicadoEm() { return publicadoEm; }
    public int getTentativas() { return tentativas; }
    public String getUltimoErro() { return ultimoErro; }
    public Instant getProximaPublicacaoEm() { return proximaPublicacaoEm; }
    public UUID getReservaToken() { return reservaToken; }
    public Instant getReservaAte() { return reservaAte; }
    public Instant getEncerradoEm() { return encerradoEm; }
    public boolean finalizado() { return publicadoEm != null || encerradoEm != null; }

    public void reservar(UUID token, Instant ate) {
        tentativas++;
        reservaToken = token;
        reservaAte = ate;
    }
    public boolean reservadoPor(UUID token) {
        return token != null && token.equals(reservaToken) && !finalizado();
    }
    public void marcarPublicado() {
        publicadoEm = Instant.now();
        ultimoErro = null;
        liberarReserva();
    }
    public void registrarFalha(String erro, Instant proxima) {
        ultimoErro = limitar(erro);
        proximaPublicacaoEm = proxima;
        liberarReserva();
    }
    public void encerrar(String erro) {
        encerradoEm = Instant.now();
        ultimoErro = limitar(erro);
        liberarReserva();
    }
    private void liberarReserva() {
        reservaToken = null;
        reservaAte = null;
    }
    private static String limitar(String erro) {
        return erro == null ? null : erro.substring(0, Math.min(1000, erro.length()));
    }
}
