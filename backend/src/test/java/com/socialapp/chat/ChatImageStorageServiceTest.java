package com.socialapp.chat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChatImageStorageServiceTest {
    @TempDir
    Path temporaryDirectory;

    @Test
    void storesValidatedPngImagesUnderTheChatUploadDirectory() throws Exception {
        var imageBytes = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB), "png", imageBytes);
        var image = new MockMultipartFile("image", "photo.png", "image/png", imageBytes.toByteArray());
        var storage = new ChatImageStorageService(temporaryDirectory.toString());

        var filename = storage.store(image);

        assertTrue(filename.endsWith(".png"));
        assertTrue(Files.isRegularFile(storage.resolve(filename)));
    }

    @Test
    void rejectsNonImageFilesEvenWhenTheyHaveAnImageFilename() {
        var image = new MockMultipartFile("image", "photo.png", "image/png", "not an image".getBytes());
        var storage = new ChatImageStorageService(temporaryDirectory.toString());

        assertThrows(IllegalArgumentException.class, () -> storage.store(image));
    }

    @Test
    void doesNotResolveFilesOutsideTheChatImageDirectory() {
        var storage = new ChatImageStorageService(temporaryDirectory.toString());

        assertThrows(IllegalArgumentException.class, () -> storage.resolve("../private.png"));
    }
}
