package com.soprag.parse;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.soprag.common.ErrorCode;
import com.soprag.config.ParseProperties;
import com.soprag.exception.BusinessException;
import jakarta.annotation.Resource;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;

@Component
public class HttpOcrClient implements OcrClient {

    @Resource
    private ParseProperties parseProperties;

    @Resource
    private ObjectMapper objectMapper;

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    @Override
    public boolean available() {
        return StringUtils.isNotBlank(parseProperties.getOcrUrl());
    }

    @Override
    public String recognize(BufferedImage image) {
        if (!available()) {
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "检测到扫描件 PDF，当前未配置 OCR 服务");
        }
        try {
            ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
            ImageIO.write(image, "png", outputStream);
            String boundary = "----sopocr" + UUID.randomUUID().toString().replace("-", "");
            byte[] body = buildMultipart(boundary, outputStream.toByteArray());
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(parseProperties.getOcrUrl()))
                    .timeout(Duration.ofSeconds(60))
                    .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                    .POST(HttpRequest.BodyPublishers.ofByteArray(body))
                    .build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new BusinessException(ErrorCode.OPERATION_ERROR, "OCR 识别失败");
            }
            return extractText(response.body());
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "OCR 识别失败");
        }
    }

    private String extractText(String body) throws Exception {
        String trimmed = StringUtils.trimToEmpty(body);
        if (trimmed.startsWith("{")) {
            JsonNode node = objectMapper.readTree(trimmed);
            if (node.hasNonNull("text")) {
                return node.get("text").asText();
            }
            if (node.has("data") && node.get("data").hasNonNull("text")) {
                return node.get("data").get("text").asText();
            }
        }
        return trimmed;
    }

    private byte[] buildMultipart(String boundary, byte[] png) {
        String header = "--" + boundary + "\r\n"
                + "Content-Disposition: form-data; name=\"file\"; filename=\"page.png\"\r\n"
                + "Content-Type: image/png\r\n\r\n";
        String footer = "\r\n--" + boundary + "--\r\n";
        byte[] headerBytes = header.getBytes(StandardCharsets.UTF_8);
        byte[] footerBytes = footer.getBytes(StandardCharsets.UTF_8);
        byte[] body = new byte[headerBytes.length + png.length + footerBytes.length];
        System.arraycopy(headerBytes, 0, body, 0, headerBytes.length);
        System.arraycopy(png, 0, body, headerBytes.length, png.length);
        System.arraycopy(footerBytes, 0, body, headerBytes.length + png.length, footerBytes.length);
        return body;
    }
}
