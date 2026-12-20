package org.stringtecnologia.string_api.ocr.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.unit.DataSize;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import org.stringtecnologia.string_api.ocr.dto.ImagemDto;
import org.stringtecnologia.string_api.ocr.model.OcrImagem;
import org.stringtecnologia.string_api.ocr.repository.OcrImagemRepository;
import org.stringtecnologia.string_api.ocr.storage.OcrStorage;
import javax.imageio.ImageIO;
import java.io.*;
import java.security.MessageDigest;
import java.util.*;

@Service
public class OcrImagemService {
    private final OcrImagemRepository imagens;
    private final OcrStorage storage;
    private final OcrCadastroPersistenciaService cadastro;
    private final OcrMiniaturaService miniaturas;
    private final long maxImageSize;
    private final long maxPixels;
    private final boolean ativo;

    public OcrImagemService(OcrImagemRepository imagens, OcrStorage storage,
                            OcrCadastroPersistenciaService cadastro,
                            OcrMiniaturaService miniaturas,
                            @Value("${ocr.processing.max-image-size:15MB}") String maxImageSize,
                            @Value("${ocr.processing.max-pixels:30000000}") long maxPixels,
                            @Value("${ocr.enabled:true}") boolean habilitado,
                            @Value("${ocr.kafka.enabled:true}") boolean kafka,
                            @Value("${ocr.kafka.consumer.enabled:true}") boolean consumer) {
        this.imagens = imagens;
        this.storage = storage;
        this.cadastro = cadastro;
        this.miniaturas = miniaturas;
        this.maxImageSize = DataSize.parse(maxImageSize).toBytes();
        this.maxPixels = maxPixels;
        this.ativo = habilitado && kafka && consumer;
        if (this.maxImageSize <= 0 || maxPixels <= 0) throw new IllegalArgumentException("Limites OCR inválidos");
    }
    public ImagemDto upload(MultipartFile file) throws Exception {
        verificarAtivo();
        if (file == null || file.isEmpty()) throw new IllegalArgumentException("Imagem vazia");
        if (file.getSize() > maxImageSize) throw new ResponseStatusException(HttpStatusCode.valueOf(413), "Imagem maior que o limite");
        byte[] bytes = file.getBytes();
        if (bytes.length > maxImageSize) throw new ResponseStatusException(HttpStatusCode.valueOf(413), "Imagem maior que o limite");
        String contentType = validarImagem(bytes);
        String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        var existente = imagens.findBySha256(hash);
        if (existente.isPresent()) return ImagemDto.from(existente.get());
        OcrImagem imagem = new OcrImagem();
        imagem.sha256 = hash;
        imagem.nomeArquivo = Optional.ofNullable(file.getOriginalFilename()).filter(n -> !n.isBlank()).orElse("imagem");
        imagem.contentType = contentType;
        imagem.storageKey = UUID.randomUUID() + (contentType.equals("image/png") ? ".png" : ".jpg");
        storage.salvar(imagem.storageKey, bytes);
        OcrImagem salva = cadastro.salvarComEvento(imagem);
        // Best effort: reutiliza bytes do upload; nao interfere no evento OCR.
        miniaturas.preparar(salva.storageKey, bytes);
        return ImagemDto.from(salva);
    }
    private String validarImagem(byte[] bytes) throws IOException {
        try (var input = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            if (input == null) throw new IllegalArgumentException("Imagem inválida");
            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) throw new IllegalArgumentException("Formato não suportado");
            var reader = readers.next();
            try {
                reader.setInput(input, true, true);
                String formato = reader.getFormatName().toLowerCase(Locale.ROOT);
                if (!Set.of("png", "jpeg", "jpg").contains(formato)) throw new IllegalArgumentException("Somente PNG/JPEG");
                int largura = reader.getWidth(0), altura = reader.getHeight(0);
                if (largura <= 0 || altura <= 0 || (long) largura * altura > maxPixels) {
                    throw new IllegalArgumentException("Dimensões inválidas ou excessivas");
                }
                return formato.equals("png") ? "image/png" : "image/jpeg";
            } finally { reader.dispose(); }
        }
    }
    @Transactional(readOnly = true)
    public ImagemDto detalhe(Long id) { return ImagemDto.from(buscarImagem(id)); }
    public record ArquivoOcr(String contentType, byte[] bytes) {}
    public ArquivoOcr obterArquivo(Long id) throws IOException {
        var imagem = buscarImagem(id);
        return new ArquivoOcr(imagem.contentType, storage.ler(imagem.storageKey));
    }
    public ArquivoOcr obterMiniatura(Long id) throws IOException {
        var imagem = buscarImagem(id);
        return new ArquivoOcr("image/jpeg", miniaturas.obter(imagem.storageKey));
    }
    // Métodos mantidos para eventuais chamadas externas antigas.
    public byte[] arquivo(Long id) throws IOException { return obterArquivo(id).bytes(); }
    @Transactional(readOnly = true)
    public String contentType(Long id) { return buscarImagem(id).contentType; }
    @Transactional(readOnly = true)
    public Page<ImagemDto> listar(Pageable pageable) {
        var pagina = PageRequest.of(pageable.getPageNumber(), 5,
                Sort.by(Sort.Direction.DESC, "id"));
        return imagens.findAll(pagina).map(ImagemDto::from);
    }

    @Transactional(readOnly = true)
    public Page<ImagemDto> buscar(String codigo, Pageable pageable) {
        if (codigo == null || codigo.isBlank()) throw new IllegalArgumentException("Informe um código para pesquisa");
        String n = OcrNormalizer.normalizar(codigo);
        if (n.length() < 3) throw new IllegalArgumentException("Código muito curto");
        String padrao = "%" + n.replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
        return imagens.buscarPorCodigo(padrao, pageable).map(ImagemDto::from);
    }
    public ImagemDto reprocessar(Long id) {
        verificarAtivo();
        return ImagemDto.from(cadastro.reprocessarComEvento(id));
    }
    private OcrImagem buscarImagem(Long id) {
        return imagens.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Imagem OCR não encontrada"));
    }
    private void verificarAtivo() {
        if (!ativo) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Processamento OCR desabilitado");
    }
}
