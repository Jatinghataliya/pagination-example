package com.example.pagination.service;

import com.example.pagination.dto.CursorPayload;
import com.example.pagination.exception.InvalidCursorException;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;

@Component
public class CursorCodec {
    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private final ObjectMapper objectMapper;
    private final SecretKeySpec secretKey;

    public CursorCodec(ObjectMapper objectMapper, @Value("${pagination.cursor.secret}") String secret) {
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalArgumentException("pagination.cursor.secret must contain at least 32 UTF-8 bytes");
        }
        this.objectMapper = objectMapper;
        this.secretKey = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), HMAC_ALGORITHM);
    }

    public String encode(CursorPayload payload) {
        try {
            String encodedPayload = Base64.getUrlEncoder().withoutPadding()
                    .encodeToString(objectMapper.writeValueAsBytes(payload));
            return encodedPayload + "." + Base64.getUrlEncoder().withoutPadding()
                    .encodeToString(sign(encodedPayload));
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Could not encode cursor payload", exception);
        }
    }

    public CursorPayload decode(String cursor) {
        try {
            if (cursor == null || cursor.isBlank()) {
                throw new InvalidCursorException();
            }
            String[] pieces = cursor.split("\\.", -1);
            if (pieces.length != 2 || pieces[0].isBlank() || pieces[1].isBlank()) {
                throw new InvalidCursorException();
            }
            byte[] suppliedSignature = Base64.getUrlDecoder().decode(pieces[1]);
            if (!MessageDigest.isEqual(sign(pieces[0]), suppliedSignature)) {
                throw new InvalidCursorException();
            }
            byte[] payloadBytes = Base64.getUrlDecoder().decode(pieces[0]);
            CursorPayload payload = objectMapper.readValue(payloadBytes, CursorPayload.class);
            if (payload.sortField() == null || payload.anchorSortValue() == null || payload.anchorId() == null
                    || payload.baseDirection() == null || payload.cursorDirection() == null
                    || payload.filterHash() == null) {
                throw new InvalidCursorException();
            }
            return payload;
        } catch (InvalidCursorException exception) {
            throw exception;
        } catch (IllegalArgumentException | IOException exception) {
            throw new InvalidCursorException();
        }
    }

    private byte[] sign(String value) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(secretKey);
            return mac.doFinal(value.getBytes(StandardCharsets.US_ASCII));
        } catch (java.security.GeneralSecurityException exception) {
            throw new IllegalStateException("HMAC-SHA256 is unavailable", exception);
        }
    }
}
