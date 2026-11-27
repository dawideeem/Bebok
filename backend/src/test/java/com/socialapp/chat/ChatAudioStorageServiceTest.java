package com.socialapp.chat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChatAudioStorageServiceTest {
    @TempDir
    Path temporaryDirectory;

    @Test
    void storesWebmAudioUnderTheChatUploadDirectory() throws Exception {
        var audioBytes = new byte[] {0x1a, 0x45, (byte) 0xdf, (byte) 0xa3, 0x01, 0x02};
        var audio = new MockMultipartFile("audio", "voice.webm", "audio/webm;codecs=opus", audioBytes);
        var storage = new ChatAudioStorageService(temporaryDirectory.toString());

        var filename = storage.store(audio);

        assertTrue(filename.endsWith(".webm"));
        assertTrue(Files.isRegularFile(storage.resolve(filename)));
        assertArrayEquals(audioBytes, Files.readAllBytes(storage.resolve(filename)));
    }

    @Test
    void acceptsMp4AudioAndUsesAnAudioOnlyExtension() throws Exception {
        var audio = new MockMultipartFile(
                "audio", "voice.m4a", "audio/mp4", new byte[] {0, 0, 0, 24, 0x66, 0x74, 0x79, 0x70});
        var storage = new ChatAudioStorageService(temporaryDirectory.toString());

        assertTrue(storage.store(audio).endsWith(".m4a"));
    }

    @Test
    void rejectsAudioWithAFalseMimeTypeOrInvalidSignature() {
        var audio = new MockMultipartFile("audio", "voice.webm", "audio/webm", "not audio".getBytes());
        var storage = new ChatAudioStorageService(temporaryDirectory.toString());

        assertThrows(IllegalArgumentException.class, () -> storage.store(audio));
    }

    @Test
    void rejectsFilesAboveTheUploadLimit() {
        var audio = new MockMultipartFile(
                "audio", "voice.webm", "audio/webm", new byte[5 * 1024 * 1024 + 1]);
        var storage = new ChatAudioStorageService(temporaryDirectory.toString());

        var exception = assertThrows(IllegalArgumentException.class, () -> storage.store(audio));
        assertEquals("Głosówka musi mieć maksymalnie 5 MB", exception.getMessage());
    }

    @Test
    void doesNotResolveFilesOutsideTheChatAudioDirectory() {
        var storage = new ChatAudioStorageService(temporaryDirectory.toString());

        assertThrows(IllegalArgumentException.class, () -> storage.resolve("../voice.webm"));
    }
}
