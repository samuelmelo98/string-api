package org.stringtecnologia.string_api.ocr.kafka;
import java.time.Instant;
public record OcrOutboxCriadoEvent(Long outboxId, Instant executarEm) {}
