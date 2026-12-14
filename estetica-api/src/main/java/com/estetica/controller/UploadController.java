package com.estetica.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Slf4j
@RestController
@RequestMapping("/api/v1/uploads")
@Tag(name = "Uploads", description = "Envio e upload de arquivos e fotos")
public class UploadController {

    private static final long MAX_IMAGE_BYTES = 5L * 1024 * 1024; // 5MB
    private static final Set<String> ALLOWED_MIMES = Set.of("image/jpeg", "image/jpg", "image/png", "image/webp", "image/gif");

    @Value("${app.upload.dir:./uploads}")
    private String uploadDir;

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('ADMIN', 'PROFISSIONAL')")
    @Operation(summary = "Fazer upload de imagem (foto de perfil, capa de procedimento ou logotipo)")
    public ResponseEntity<?> uploadImagem(@RequestParam("file") MultipartFile file) {
        if (file == null || file.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("message", "Nenhum arquivo enviado"));
        }

        if (file.getSize() > MAX_IMAGE_BYTES) {
            return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE)
                    .body(Map.of("message", "A imagem deve ter no máximo 5 MB."));
        }

        String originalFilename = file.getOriginalFilename();
        String contentType = file.getContentType();

        // Validar MIME declarado (rejeita SVG/HTML/JS)
        if (contentType == null || !ALLOWED_MIMES.contains(contentType.toLowerCase())) {
            return ResponseEntity.status(HttpStatus.UNSUPPORTED_MEDIA_TYPE)
                    .body(Map.of("message", "Apenas imagens JPG, PNG, WEBP ou GIF são permitidas."));
        }

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(Map.of("message", "Não foi possível ler o arquivo enviado."));
        }

        // Validação real de assinatura (magic bytes) — impede arquivos falsificados renomeados para .jpg
        String detectedExtension = detectarExtensaoPorMagicBytes(bytes);
        if (detectedExtension == null) {
            return ResponseEntity.status(HttpStatus.UNSUPPORTED_MEDIA_TYPE)
                    .body(Map.of("message", "Conteúdo do arquivo inválido. Envie uma imagem JPG, PNG, WEBP ou GIF real."));
        }

        String safeName = UUID.randomUUID() + detectedExtension;

        try {
            Path targetDir = Paths.get(uploadDir).toAbsolutePath().normalize();
            if (!Files.exists(targetDir)) {
                Files.createDirectories(targetDir);
            }

            Path targetFile = targetDir.resolve(safeName).normalize();
            if (!targetFile.startsWith(targetDir)) {
                return ResponseEntity.badRequest().body(Map.of("message", "Caminho de arquivo inválido."));
            }

            try (ByteArrayInputStream inputStream = new ByteArrayInputStream(bytes)) {
                Files.copy(inputStream, targetFile, StandardCopyOption.REPLACE_EXISTING);
            }

            log.info("Upload de imagem realizado com sucesso: {} -> {}", originalFilename, safeName);

            String publicUrl = "/uploads/" + safeName;
            return ResponseEntity.ok(Map.of(
                    "url", publicUrl,
                    "filename", safeName,
                    "size", bytes.length
            ));

        } catch (IOException e) {
            log.error("Erro ao salvar arquivo de upload", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("message", "Falha ao processar e salvar a imagem enviada"));
        }
    }

    private String detectarExtensaoPorMagicBytes(byte[] data) {
        if (data == null || data.length < 12) return null;

        // JPEG: FF D8 FF
        if ((data[0] & 0xFF) == 0xFF && (data[1] & 0xFF) == 0xD8 && (data[2] & 0xFF) == 0xFF) {
            return ".jpg";
        }
        // PNG: 89 50 4E 47 0D 0A 1A 0A
        if ((data[0] & 0xFF) == 0x89 && data[1] == 0x50 && data[2] == 0x4E && data[3] == 0x47) {
            return ".png";
        }
        // GIF: GIF87a ou GIF89a
        if (data[0] == 'G' && data[1] == 'I' && data[2] == 'F' && data[3] == '8') {
            return ".gif";
        }
        // WEBP: RIFF....WEBP
        if (data[0] == 'R' && data[1] == 'I' && data[2] == 'F' && data[3] == 'F'
                && data[8] == 'W' && data[9] == 'E' && data[10] == 'B' && data[11] == 'P') {
            return ".webp";
        }
        return null;
    }
}

