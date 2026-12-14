package com.campusmarket.m01auth.mail;

import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.HexFormat;

/** Explicit dev/test bean only. No HTTP inbox, no logging of codes. OS-local files only. */
public final class MockMailSender implements MailSender {
    private final Path directory;
    public MockMailSender(Path directory) { this.directory = directory.toAbsolutePath().normalize(); }
    @Override public synchronized void sendVerificationCode(String recipient, String code) {
        if (recipient == null || recipient.isBlank() || code == null || !code.matches("[0-9]{6}")) {
            throw new IllegalArgumentException("Recipient and six-digit code required");
        }
        try {
            Files.createDirectories(directory);
            String name = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(recipient.getBytes(StandardCharsets.UTF_8)));
            Path file = directory.resolve(name + ".txt");
            // Keep at most 1000 mailbox files. Existing recipients overwrite their last delivery.
            try (var files = Files.list(directory)) {
                if (!Files.exists(file) && files.limit(1000).count() >= 1000) {
                    throw new IllegalStateException("Development mailbox capacity reached");
                }
            }
            Files.writeString(file, "Development only\nRecipient: " + recipient + "\nCode: " + code + "\n", StandardCharsets.UTF_8);
        } catch (Exception failure) {
            throw new MailDeliveryException("Development mail delivery failed", failure);
        }
    }
}
