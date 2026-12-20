-- Stop all v1 consumers/publishers before this migration. No destructive DDL.
ALTER TABLE tb_ocr_imagem ADD COLUMN ciclo BIGINT NOT NULL DEFAULT 1;
ALTER TABLE tb_ocr_outbox ADD COLUMN ciclo BIGINT NOT NULL DEFAULT 1;
ALTER TABLE tb_ocr_outbox ADD COLUMN numero_tentativa INTEGER NOT NULL DEFAULT 0;
ALTER TABLE tb_ocr_outbox ADD COLUMN proxima_publicacao_em TIMESTAMPTZ NOT NULL DEFAULT now();
ALTER TABLE tb_ocr_outbox ADD COLUMN reserva_token UUID;
ALTER TABLE tb_ocr_outbox ADD COLUMN reserva_ate TIMESTAMPTZ;
ALTER TABLE tb_ocr_outbox ADD COLUMN encerrado_em TIMESTAMPTZ;

-- v1 numeric messages cannot identify cycles. Preserve history; retire pending v1 jobs.
UPDATE tb_ocr_outbox SET encerrado_em = now(),
    ultimo_erro = 'Evento legado encerrado na migração v2; reprocessamento manual se necessário'
WHERE publicado_em IS NULL;
UPDATE tb_ocr_imagem SET status = 'ERRO', processado_em = NULL,
    erro = 'Ciclo legado encerrado na migração v2; solicite reprocessamento manual'
WHERE status IN ('PENDENTE', 'PROCESSANDO');

CREATE UNIQUE INDEX uq_ocr_outbox_ciclo_tentativa_v2
    ON tb_ocr_outbox (imagem_id, ciclo, numero_tentativa) WHERE numero_tentativa > 0;
CREATE INDEX idx_ocr_outbox_recuperacao_v2 ON tb_ocr_outbox (id)
    WHERE publicado_em IS NULL AND encerrado_em IS NULL AND numero_tentativa > 0;
