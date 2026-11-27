package com.socialapp.post;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Iterator;
import java.util.UUID;

@Service
public class PostImageStorageService {
    private static final long MAX_IMAGE_BYTES = 5 * 1024 * 1024;
    private final Path imageDirectory;

    public PostImageStorageService(@Value("${app.upload-dir}") String uploadDirectory) {
        this.imageDirectory = Path.of(uploadDirectory).toAbsolutePath().normalize().resolve("posts").normalize();
    }

    public String store(MultipartFile image) throws IOException {
        if (image.isEmpty() || image.getSize() > MAX_IMAGE_BYTES) {
            throw new IllegalArgumentException("Zdjęcie musi mieć maksymalnie 5 MB");
        }

        String extension;
        try (var input = image.getInputStream();
             ImageInputStream imageInput = ImageIO.createImageInputStream(input)) {
            if (imageInput == null) {
                throw new IllegalArgumentException("Nieprawidłowy plik zdjęcia");
            }
            Iterator<ImageReader> readers = ImageIO.getImageReaders(imageInput);
            if (!readers.hasNext()) {
                throw new IllegalArgumentException("Dozwolone formaty zdjęć to JPG i PNG");
            }
            var reader = readers.next();
            try {
                reader.setInput(imageInput, true, true);
                var format = reader.getFormatName();
                if (!"png".equalsIgnoreCase(format) && !"jpeg".equalsIgnoreCase(format)
                        && !"jpg".equalsIgnoreCase(format)) {
                    throw new IllegalArgumentException("Dozwolone formaty zdjęć to JPG i PNG");
                }
                if (reader.getWidth(0) > 4096 || reader.getHeight(0) > 4096) {
                    throw new IllegalArgumentException("Maksymalny rozmiar zdjęcia to 4096 × 4096 px");
                }
                extension = "png".equalsIgnoreCase(format) ? ".png" : ".jpg";
            } catch (IOException exception) {
                throw new IllegalArgumentException("Nieprawidłowy plik zdjęcia", exception);
            } finally {
                reader.dispose();
            }
        }

        Files.createDirectories(imageDirectory);
        var filename = UUID.randomUUID() + extension;
        image.transferTo(resolvePath(filename));
        return filename;
    }

    public Path resolve(String filename) {
        if (filename == null || filename.isBlank()) {
            throw new IllegalArgumentException("Nie znaleziono zdjęcia");
        }
        var image = resolvePath(filename);
        if (!Files.isRegularFile(image)) {
            throw new IllegalArgumentException("Nie znaleziono zdjęcia");
        }
        return image;
    }

    public void delete(String filename) throws IOException {
        if (filename != null) {
            Files.deleteIfExists(resolvePath(filename));
        }
    }

    private Path resolvePath(String filename) {
        var image = imageDirectory.resolve(filename).normalize();
        if (!image.getParent().equals(imageDirectory)) {
            throw new IllegalArgumentException("Nieprawidłowa nazwa pliku");
        }
        return image;
    }
}
