package com.mixyn.check;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Where OutfitCHECK photos are kept: a folder of their own, which is NOT served at /images/** like the
 * item pictures. A photo of a person leaves the server only through CheckController, after the check
 * that the one asking may see it.
 */
@Component
public class PrivatePhotos {

    private final Path dir;

    public PrivatePhotos(@Value("${mixyn.check-dir}") String checkDir) {
        this.dir = Path.of(checkDir).toAbsolutePath().normalize();
        try {
            Files.createDirectories(dir);
        } catch (IOException e) {
            throw new UncheckedIOException("Can't create photo folder " + dir, e);
        }
    }

    /** @param extension "jpg" for a photo, "png" for a cut-out */
    String save(byte[] picture, String extension) {
        String fileName = UUID.randomUUID() + "." + extension;
        try {
            Files.write(dir.resolve(fileName), picture);
        } catch (IOException e) {
            throw new UncheckedIOException("Can't save photo " + fileName, e);
        }
        return fileName;
    }

    byte[] read(String fileName) {
        try {
            return Files.readAllBytes(dir.resolve(fileName));
        } catch (IOException e) {
            throw new UncheckedIOException("Can't read photo " + fileName, e);
        }
    }

    void delete(String fileName) {
        try {
            Files.deleteIfExists(dir.resolve(fileName));
        } catch (IOException ignored) {
            // a leftover file is harmless: nothing points to it
        }
    }
}
