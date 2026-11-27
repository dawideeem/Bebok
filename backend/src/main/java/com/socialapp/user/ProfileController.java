package com.socialapp.user;

import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import java.io.IOException;
import java.util.Iterator;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

@RestController
@RequestMapping("/api")
public class ProfileController {
    private static final long MAX_PHOTO_BYTES = 5 * 1024 * 1024;
    private final UserRepository users;
    private final UserPresenceService presence;
    private final Path uploadDirectory;

    public ProfileController(
            UserRepository users,
            UserPresenceService presence,
            @Value("${app.upload-dir}") String uploadDirectory) {
        this.users = users;
        this.presence = presence;
        this.uploadDirectory = Path.of(uploadDirectory).toAbsolutePath().normalize();
    }

    @GetMapping("/profile")
    public PublicProfile getOwnProfile(@AuthenticationPrincipal UserAccount user) {
        return PublicProfile.fromOwn(user);
    }

    @PutMapping("/profile")
    public PublicProfile updateProfile(@AuthenticationPrincipal UserAccount user,
                                       @Valid @RequestBody UpdateProfileRequest request) {
        user.setDisplayName(request.displayName().trim());
        user.setBio(request.bio() == null ? "" : request.bio().trim());
        return PublicProfile.fromOwn(users.save(user));
    }

    @PatchMapping("/profile/status")
    public PublicProfile updateStatus(@AuthenticationPrincipal UserAccount user,
                                     @Valid @RequestBody UpdateStatusRequest request) {
        if (request.availability() == PresenceStatus.OFFLINE) {
            throw new IllegalArgumentException("Status offline jest ustawiany automatycznie");
        }
        user.setAvailability(request.availability());
        user.setCustomStatus(request.customStatus() == null ? "" : request.customStatus().trim());
        var updatedUser = users.save(user);
        presence.refresh(updatedUser.getUsername());
        return PublicProfile.fromOwn(updatedUser);
    }

    @GetMapping("/users/{username}")
    public PublicProfile getUser(@PathVariable String username) {
        return users.findByUsernameIgnoreCase(username.trim())
                .map(user -> PublicProfile.from(user, presence.isOnline(user.getUsername())))
                .orElseThrow(() -> new IllegalArgumentException("Nie znaleziono użytkownika"));
    }

    @PutMapping("/profile/photo")
    public PublicProfile uploadPhoto(@AuthenticationPrincipal UserAccount user,
                                     @RequestParam("photo") MultipartFile photo) throws IOException {
        if (photo.isEmpty() || photo.getSize() > MAX_PHOTO_BYTES) {
            throw new IllegalArgumentException("Zdjęcie musi mieć maksymalnie 5 MB");
        }
        String extension;
        try (var input = photo.getInputStream(); ImageInputStream imageInput = ImageIO.createImageInputStream(input)) {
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
                if (!"png".equalsIgnoreCase(format) && !"jpeg".equalsIgnoreCase(format) &&
                        !"jpg".equalsIgnoreCase(format)) {
                    throw new IllegalArgumentException("Dozwolone formaty zdjęć to JPG i PNG");
                }
                if (reader.getWidth(0) > 4096 || reader.getHeight(0) > 4096) {
                    throw new IllegalArgumentException("Maksymalny rozmiar zdjęcia to 4096 × 4096 px");
                }
                extension = "png".equalsIgnoreCase(format) ? ".png" : ".jpg";
            } finally {
                reader.dispose();
            }
        }
        Files.createDirectories(uploadDirectory);
        var filename = UUID.randomUUID() + extension;
        var destination = uploadDirectory.resolve(filename).normalize();
        if (!destination.getParent().equals(uploadDirectory)) {
            throw new IllegalArgumentException("Nieprawidłowa nazwa pliku");
        }
        photo.transferTo(destination);
        user.setPhotoPath(filename);
        return PublicProfile.fromOwn(users.save(user));
    }

    @GetMapping("/users/{id}/photo")
    public ResponseEntity<FileSystemResource> getPhoto(@PathVariable Long id) {
        var user = users.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Nie znaleziono użytkownika"));
        if (user.getPhotoPath() == null) {
            return ResponseEntity.notFound().build();
        }
        var photo = uploadDirectory.resolve(user.getPhotoPath()).normalize();
        if (!photo.getParent().equals(uploadDirectory) || !Files.isRegularFile(photo)) {
            return ResponseEntity.notFound().build();
        }
        var contentType = user.getPhotoPath().endsWith(".png") ? MediaType.IMAGE_PNG : MediaType.IMAGE_JPEG;
        return ResponseEntity.ok().contentType(contentType)
                .cacheControl(CacheControl.noCache())
                .body(new FileSystemResource(photo));
    }
}
