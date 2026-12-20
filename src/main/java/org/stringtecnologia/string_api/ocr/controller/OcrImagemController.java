package org.stringtecnologia.string_api.ocr.controller;

import org.springframework.data.domain.*;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.access.prepost.PreAuthorize;
import org.stringtecnologia.string_api.ocr.sse.OcrSseService;
import org.stringtecnologia.string_api.ocr.dto.ImagemDto;
import org.stringtecnologia.string_api.ocr.service.OcrImagemService;

@RestController
@RequestMapping("/api/ocr/imagens")
public class OcrImagemController {
    private final OcrImagemService service;

    private final OcrSseService sse;

    public OcrImagemController(OcrImagemService service, OcrSseService sse) {
        this.service = service;
        this.sse = sse;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ImagemDto> upload(@RequestPart("arquivo") MultipartFile arquivo) throws Exception {
        return ResponseEntity.accepted().body(service.upload(arquivo));
    }

    @GetMapping("/{id}")
    public ImagemDto detalhe(@PathVariable Long id) {
        return service.detalhe(id);
    }

    @PreAuthorize("isAuthenticated()")
    @GetMapping(value = "/{id}/eventos", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public ResponseEntity<SseEmitter> eventos(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok().contentType(MediaType.TEXT_EVENT_STREAM)
                .header(HttpHeaders.CACHE_CONTROL, "no-cache, no-transform")
                .header("X-Accel-Buffering", "no")
                .body(sse.abrir(id, jwt == null ? null : jwt.getExpiresAt()));
    }

    @GetMapping
    public Page<ImagemDto> listar(@PageableDefault(size = 5) Pageable pageable) {
        return service.listar(pageable);
    }

    @GetMapping("/buscar")
    public Page<ImagemDto> buscar(@RequestParam String codigo, @PageableDefault(size = 20) Pageable pageable) {
        return service.buscar(codigo, pageable);
    }

    @GetMapping("/{id}/arquivo")
    public ResponseEntity<byte[]> arquivo(@PathVariable Long id) throws Exception {
        var arquivo = service.obterArquivo(id);
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(arquivo.contentType()))
                .header(HttpHeaders.CACHE_CONTROL, "private, max-age=60").body(arquivo.bytes());
    }

    @PreAuthorize("isAuthenticated()")
    @GetMapping("/{id}/miniatura")
    public ResponseEntity<byte[]> miniatura(@PathVariable Long id) throws Exception {
        var miniatura = service.obterMiniatura(id);
        return ResponseEntity.ok()
                .contentType(MediaType.IMAGE_JPEG)
                .header(HttpHeaders.CACHE_CONTROL, "private, max-age=600")
                .header(HttpHeaders.VARY, HttpHeaders.AUTHORIZATION)
                .body(miniatura.bytes());
    }

    @PostMapping("/{id}/reprocessar")
    public ImagemDto reprocessar(@PathVariable Long id) {
        return service.reprocessar(id);
    }
}
