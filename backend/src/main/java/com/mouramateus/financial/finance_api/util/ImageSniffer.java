package com.mouramateus.financial.finance_api.util;

import java.util.Optional;

// Descobre o formato REAL de uma imagem pelos primeiros bytes (magic numbers).
// O Content-Type e o nome do arquivo vêm do cliente e podem mentir; só os tipos
// abaixo (JPEG, PNG, GIF, WEBP) são aceitos como foto de perfil.
public final class ImageSniffer {

    public record ImageType(String contentType, String extension) {}

    private ImageSniffer() {}

    public static Optional<ImageType> detect(byte[] b) {
        if (b == null || b.length < 12) {
            return Optional.empty();
        }

        if ((b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF) {
            return Optional.of(new ImageType("image/jpeg", "jpg"));
        }

        if ((b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G'
                && b[4] == 0x0D && b[5] == 0x0A && b[6] == 0x1A && b[7] == 0x0A) {
            return Optional.of(new ImageType("image/png", "png"));
        }

        if (b[0] == 'G' && b[1] == 'I' && b[2] == 'F' && b[3] == '8'
                && (b[4] == '7' || b[4] == '9') && b[5] == 'a') {
            return Optional.of(new ImageType("image/gif", "gif"));
        }

        if (b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F'
                && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P') {
            return Optional.of(new ImageType("image/webp", "webp"));
        }

        return Optional.empty();
    }
}
