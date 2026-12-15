package com.spendwise.receipt;

import com.spendwise.common.ApiException;
import com.spendwise.config.AppProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.UUID;

/** Stores receipt photos outside the web root. They are only served through endpoints that check the owner. */
@Slf4j
@Component
public class ImageStore {
    private static final byte[] PNG = HexFormat.of().parseHex("89504e470d0a1a0a");
    private final Path dir;

    public ImageStore(AppProperties props) throws IOException {
        dir = Path.of(props.uploadDir()).toAbsolutePath().normalize();
        Files.createDirectories(dir);
    }

    /** The type is decided by the file's first bytes; the client's file name and type are never trusted. */
    public String save(MultipartFile file) {
        if (file == null || file.isEmpty()) throw ApiException.badRequest("Choose a receipt image (JPG or PNG)");
        try {
            byte[] bytes = file.getBytes();
            boolean jpeg = bytes.length > 3 && (bytes[0] & 0xff) == 0xff && (bytes[1] & 0xff) == 0xd8 && (bytes[2] & 0xff) == 0xff;
            boolean png = bytes.length > 8 && Arrays.equals(Arrays.copyOf(bytes, 8), PNG);
            if (!jpeg && !png) throw ApiException.badRequest("Only JPG, JPEG and PNG images are allowed");
            String name = UUID.randomUUID() + (png ? ".png" : ".jpg");
            Files.write(dir.resolve(name), bytes);
            return name;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public static String mimeType(String name) {
        return name.endsWith(".png") ? MediaType.IMAGE_PNG_VALUE : MediaType.IMAGE_JPEG_VALUE;
    }

    public void delete(String name) {
        if (name == null) return;
        try {
            Files.deleteIfExists(dir.resolve(Path.of(name).getFileName()));
        } catch (IOException e) {
            log.warn("Could not delete receipt image: {}", e.getMessage());
        }
    }

    public ResponseEntity<FileSystemResource> serve(String name) {
        Path file = dir.resolve(Path.of(name).getFileName());
        if (!Files.exists(file)) throw ApiException.notFound("Image not found");
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(mimeType(name)))
                .cacheControl(CacheControl.maxAge(Duration.ofMinutes(5)).cachePrivate()).body(new FileSystemResource(file));
    }
}
