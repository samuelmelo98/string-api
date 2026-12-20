package org.stringtecnologia.string_api.ocr.service;

import tools.jackson.databind.json.JsonMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Component
public class OcrExtractorQuarkus implements OcrExtractor {
    private final HttpClient http;
    private final JsonMapper json = JsonMapper.builder().build();
    private final OcrBarcodeExtractor barcodeExtractor;
    private final double minConfidence;
    private final URI endpoint;
    private final String apiKey;
    private final int timeoutSeconds;

    public OcrExtractorQuarkus(
            @Value("${ocr.quarkus.url:http://localhost:8081/api/v1/ocr/extrair}") String url,
            @Value("${ocr.quarkus.api-key}") String apiKey,
            @Value("${ocr.quarkus.timeout-seconds:240}") int timeoutSeconds,
            @Value("${ocr.quarkus.connect-timeout-seconds:10}") int connectTimeoutSeconds,
            @Value("${ocr.processing.min-confidence:0.70}") double minConfidence,
            OcrBarcodeExtractor barcodeExtractor) {
        this.http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(connectTimeoutSeconds)).build();
        this.minConfidence = minConfidence;
        this.barcodeExtractor = barcodeExtractor;
        if (minConfidence < 0 || minConfidence > 1 || !Double.isFinite(minConfidence)) throw new IllegalArgumentException("Confiança OCR inválida");
        this.endpoint = URI.create(url);
        this.apiKey = apiKey;
        this.timeoutSeconds = timeoutSeconds;
    }

    @Override
    public List<Achado> extrair(byte[] imagem) throws Exception {
        String boundary = "ocr-" + UUID.randomUUID();
        boolean png = imagem.length >= 8 && (imagem[0] & 255) == 137 && imagem[1] == 80 && imagem[2] == 78 && imagem[3] == 71;
        String mime = png ? "image/png" : "image/jpeg";
        String filename = png ? "imagem.png" : "imagem.jpg";
        byte[] header = ("--" + boundary + "\r\n"
                + "Content-Disposition: form-data; name=\"arquivo\"; filename=\"" + filename + "\"\r\n"
                + "Content-Type: " + mime + "\r\n\r\n").getBytes(StandardCharsets.UTF_8);
        byte[] footer = ("\r\n--" + boundary + "--\r\n")
                .getBytes(StandardCharsets.UTF_8);
        HttpRequest request = HttpRequest.newBuilder(endpoint)
                .timeout(Duration.ofSeconds(timeoutSeconds))
                .header("X-API-Key", apiKey)
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .POST(HttpRequest.BodyPublishers.concat(HttpRequest.BodyPublishers.ofByteArray(header),
                        HttpRequest.BodyPublishers.ofByteArray(imagem), HttpRequest.BodyPublishers.ofByteArray(footer)))
                .build();
        HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200) {
            throw new IllegalStateException("Motor Quarkus retornou HTTP " + response.statusCode());
        }
        OcrResponse result = json.readValue(response.body(), OcrResponse.class);
        Map<String, Achado> únicos = new LinkedHashMap<>();
        for (Achado achado : barcodeExtractor.extrair(imagem)) {
            String key = OcrNormalizer.normalizar(achado.valor());
            if (!key.isEmpty()) únicos.putIfAbsent(key, achado);
        }
        if (result.lines() != null) {
            for (OcrLine line : result.lines()) {
                if (line.text() == null || line.text().isBlank() || line.confidence() < minConfidence) continue;
                String key = OcrNormalizer.normalizar(line.text());
                if (!key.isEmpty()) únicos.putIfAbsent(key, new Achado(line.text(), "OCR"));
            }
        }
        return new ArrayList<>(únicos.values());
    }

    public record OcrResponse(String engine, long durationMs, List<OcrLine> lines) {}
    public record OcrLine(String text, String normalized, double confidence, int[][] box, int angle) {}
}
