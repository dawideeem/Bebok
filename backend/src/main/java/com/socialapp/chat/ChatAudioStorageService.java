package com.socialapp.chat;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

@Service
public class ChatAudioStorageService {
    private static final long MAX_AUDIO_BYTES = 5 * 1024 * 1024;
    private final Path audioDirectory;

    public ChatAudioStorageService(@Value("${app.upload-dir}") String uploadDirectory) {
        this.audioDirectory = Path.of(uploadDirectory).toAbsolutePath().normalize()
                .resolve("chat").resolve("audio").normalize();
    }

    public String store(MultipartFile audio) throws IOException {
        if (audio.isEmpty() || audio.getSize() > MAX_AUDIO_BYTES) {
            throw new IllegalArgumentException("Głosówka musi mieć maksymalnie 5 MB");
        }

        var extension = validatedExtension(audio);
        Files.createDirectories(audioDirectory);
        var filename = UUID.randomUUID() + extension;
        var destination = audioDirectory.resolve(filename).normalize();
        if (!destination.getParent().equals(audioDirectory)) {
            throw new IllegalArgumentException("Nieprawidłowa nazwa pliku");
        }
        audio.transferTo(destination);
        return filename;
    }

    public Path resolve(String filename) {
        var audio = audioDirectory.resolve(filename).normalize();
        if (!audio.getParent().equals(audioDirectory) || !Files.isRegularFile(audio)) {
            throw new IllegalArgumentException("Nie znaleziono głosówki");
        }
        return audio;
    }

    public void delete(String filename) throws IOException {
        if (filename != null) {
            var audio = audioDirectory.resolve(filename).normalize();
            if (!audio.getParent().equals(audioDirectory)) {
                throw new IllegalArgumentException("Nieprawidłowa nazwa pliku");
            }
            Files.deleteIfExists(audio);
        }
    }

    private String validatedExtension(MultipartFile audio) throws IOException {
        var contentType = audio.getContentType();
        var mimeType = contentType == null
                ? ""
                : contentType.split(";", 2)[0].trim().toLowerCase();
        byte[] header;
        try (var input = audio.getInputStream()) {
            header = input.readNBytes(12);
        }

        if (mimeType.equals("audio/webm") && startsWith(header, new byte[] {0x1a, 0x45, (byte) 0xdf, (byte) 0xa3})) {
            return ".webm";
        }
        if (mimeType.equals("audio/ogg") && startsWith(header, "OggS".getBytes(StandardCharsets.US_ASCII))) {
            return ".ogg";
        }
        if (mimeType.equals("audio/mp4") && containsAt(header, 4, "ftyp".getBytes(StandardCharsets.US_ASCII))) {
            return ".m4a";
        }
        throw new IllegalArgumentException("Dozwolone formaty głosówek to WebM, Ogg i MP4");
    }

    private boolean startsWith(byte[] value, byte[] prefix) {
        if (value.length < prefix.length) {
            return false;
        }
        for (var index = 0; index < prefix.length; index++) {
            if (value[index] != prefix[index]) {
                return false;
            }
        }
        return true;
    }

    private boolean containsAt(byte[] value, int offset, byte[] expected) {
        if (value.length < offset + expected.length) {
            return false;
        }
        for (var index = 0; index < expected.length; index++) {
            if (value[offset + index] != expected[index]) {
                return false;
            }
        }
        return true;
    }
}
