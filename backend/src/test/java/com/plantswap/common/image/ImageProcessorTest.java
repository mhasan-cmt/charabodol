package com.plantswap.common.image;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.drew.imaging.ImageMetadataReader;
import com.drew.metadata.Metadata;
import com.drew.metadata.exif.GpsDirectory;
import com.plantswap.common.ApiException;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

class ImageProcessorTest {

    private final ImageProcessor processor = new ImageProcessor();

    @Test
    void EC18_gpsExifIsStrippedAndOrientationHonoured() throws Exception {
        byte[] input = TestImages.jpegWithGpsAndOrientation(200, 100, 6);
        Metadata before = ImageMetadataReader.readMetadata(new ByteArrayInputStream(input));
        assertThat(before.getFirstDirectoryOfType(GpsDirectory.class)).as("fixture has GPS").isNotNull();

        byte[] out = processor.toWebp(input, 512);

        assertThat(new String(out, 0, 4, StandardCharsets.US_ASCII)).isEqualTo("RIFF");
        assertThat(new String(out, 8, 4, StandardCharsets.US_ASCII)).isEqualTo("WEBP");
        String raw = new String(out, StandardCharsets.ISO_8859_1);
        assertThat(raw).doesNotContain("Exif").doesNotContain("EXIF").doesNotContain("XMP");
        Metadata after = ImageMetadataReader.readMetadata(new ByteArrayInputStream(out));
        assertThat(after.getFirstDirectoryOfType(GpsDirectory.class)).isNull();

        BufferedImage decoded = ImageIO.read(new ByteArrayInputStream(out));
        assertThat(decoded.getWidth()).isEqualTo(100); // rotated 90° per Orientation=6
        assertThat(decoded.getHeight()).isEqualTo(200);
    }

    @Test
    void largeImagesAreScaledToMaxSideKeepingAspect() throws Exception {
        BufferedImage decoded = ImageIO.read(new ByteArrayInputStream(processor.toWebp(TestImages.png(2000, 1000), 512)));
        assertThat(decoded.getWidth()).isEqualTo(512);
        assertThat(decoded.getHeight()).isEqualTo(256);
    }

    @Test
    void EC17_svgAndScriptsAreRejectedByMagicBytes() {
        byte[] svg = "<svg xmlns=\"http://www.w3.org/2000/svg\"><script>alert(1)</script></svg>".getBytes();
        assertCode(() -> processor.toWebp(svg, 512), "IMAGE_UNSUPPORTED_TYPE");
        byte[] html = "<html><body>hi</body></html>".getBytes();
        assertCode(() -> processor.toWebp(html, 512), "IMAGE_UNSUPPORTED_TYPE");
    }

    @Test
    void EC17_truncatedJpegIsRejectedNotCrashed() {
        byte[] jpeg = TestImages.jpeg(50, 50);
        byte[] truncated = java.util.Arrays.copyOf(jpeg, 20);
        assertCode(() -> processor.toWebp(truncated, 512), "IMAGE_INVALID");
    }

    @Test
    void EC17_oversizedUploadIsRejected() {
        byte[] huge = new byte[ImageProcessor.MAX_BYTES + 1];
        assertCode(() -> processor.toWebp(huge, 512), "PAYLOAD_TOO_LARGE");
    }

    @Test
    void EC21_heicGetsAClearCode() {
        byte[] heic = new byte[32];
        System.arraycopy("ftypheic".getBytes(StandardCharsets.US_ASCII), 0, heic, 4, 8);
        assertCode(() -> processor.toWebp(heic, 512), "IMAGE_HEIC_UNSUPPORTED");
    }

    @Test
    void EC19_extremeDimensionsAreRejectedBeforeDecoding() {
        byte[] wide = TestImages.png(ImageProcessor.MAX_DECODE_SIDE + 1, 1);
        assertCode(() -> processor.toWebp(wide, 512), "IMAGE_DIMENSIONS_TOO_LARGE");
    }

    private static void assertCode(org.assertj.core.api.ThrowableAssert.ThrowingCallable call, String code) {
        assertThatThrownBy(call).isInstanceOf(ApiException.class).extracting("code").isEqualTo(code);
    }
}
