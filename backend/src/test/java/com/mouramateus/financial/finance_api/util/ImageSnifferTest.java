package com.mouramateus.financial.finance_api.util;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ImageSnifferTest {

    private static byte[] withPrefix(byte[] prefix) {
        byte[] b = new byte[32];
        System.arraycopy(prefix, 0, b, 0, prefix.length);
        return b;
    }

    @Test
    void detectsJpeg() {
        var type = ImageSniffer.detect(withPrefix(new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0}));
        assertThat(type).hasValueSatisfying(t -> {
            assertThat(t.contentType()).isEqualTo("image/jpeg");
            assertThat(t.extension()).isEqualTo("jpg");
        });
    }

    @Test
    void detectsPng() {
        var type = ImageSniffer.detect(withPrefix(new byte[]{(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A}));
        assertThat(type).hasValueSatisfying(t -> assertThat(t.contentType()).isEqualTo("image/png"));
    }

    @Test
    void detectsGif() {
        var type = ImageSniffer.detect(withPrefix("GIF89a".getBytes()));
        assertThat(type).hasValueSatisfying(t -> assertThat(t.contentType()).isEqualTo("image/gif"));
    }

    @Test
    void detectsWebp() {
        byte[] b = withPrefix("RIFF".getBytes());
        System.arraycopy("WEBP".getBytes(), 0, b, 8, 4);
        assertThat(ImageSniffer.detect(b)).hasValueSatisfying(t -> assertThat(t.contentType()).isEqualTo("image/webp"));
    }

    @Test
    void rejectsHtmlAndSvgEvenIfClientClaimsAnImageType() {
        assertThat(ImageSniffer.detect("<html><script>alert(1)</script></html>".getBytes())).isEmpty();
        assertThat(ImageSniffer.detect("<svg xmlns=\"http://www.w3.org/2000/svg\" onload=\"alert(1)\"/>".getBytes())).isEmpty();
    }

    @Test
    void rejectsNullAndTooShortInput() {
        assertThat(ImageSniffer.detect(null)).isEmpty();
        assertThat(ImageSniffer.detect(new byte[]{1, 2, 3})).isEmpty();
    }
}
