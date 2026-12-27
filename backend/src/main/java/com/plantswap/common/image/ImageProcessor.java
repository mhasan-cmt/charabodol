package com.plantswap.common.image;

import com.drew.imaging.ImageMetadataReader;
import com.drew.metadata.exif.ExifIFD0Directory;
import com.plantswap.common.ApiException;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Iterator;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReadParam;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.MemoryCacheImageOutputStream;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * Decodes an untrusted upload and re-encodes it as WebP (EC17, EC18). The output never carries the
 * original bytes or metadata: pixels are redrawn into a fresh image, so EXIF/GPS cannot survive.
 * EC19: runs on the request thread, but a semaphore caps concurrent decodes and subsampling caps memory per decode.
 */
@Component
public class ImageProcessor {

    public static final int MAX_BYTES = 10 * 1024 * 1024;
    static final int MAX_DECODE_SIDE = 8000;
    static final long MAX_PIXELS = 50_000_000L; // 50 MP covers phone cameras; rejects 8000x8000 PNG bombs
    private static final float WEBP_QUALITY = 0.8f;

    /** EC19: at most this many decodes at once; extra requests wait briefly, then get 503. */
    static final int MAX_CONCURRENT = Math.max(2, Runtime.getRuntime().availableProcessors() / 2);
    private static final long QUEUE_WAIT_SECONDS = 20;
    private final Semaphore permits = new Semaphore(MAX_CONCURRENT, true);

    public record Processed(byte[] full, int width, int height, byte[] thumb) {}

    public byte[] toWebp(byte[] input, int maxSide) {
        return bounded(() -> encodeWebp(load(input, maxSide)));
    }

    /** One decode, two outputs: the full image and a thumbnail scaled down from it. */
    public Processed toWebpWithThumb(byte[] input, int maxSide, int thumbSide) {
        return bounded(() -> {
            BufferedImage full = load(input, maxSide);
            byte[] thumb = encodeWebp(scaleDown(full, thumbSide));
            return new Processed(encodeWebp(full), full.getWidth(), full.getHeight(), thumb);
        });
    }

    private BufferedImage load(byte[] input, int maxSide) {
        if (input.length > MAX_BYTES) throw new ApiException(HttpStatus.PAYLOAD_TOO_LARGE, "PAYLOAD_TOO_LARGE");
        checkFormat(input);
        BufferedImage img = decode(input, maxSide);
        img = applyExifOrientation(img, exifOrientation(input));
        return scaleDown(img, maxSide);
    }

    private <T> T bounded(Supplier<T> work) {
        try {
            if (!permits.tryAcquire(QUEUE_WAIT_SECONDS, TimeUnit.SECONDS)) {
                throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "IMAGE_BUSY");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "IMAGE_BUSY");
        }
        try {
            return work.get();
        } finally {
            permits.release();
        }
    }

    /** Magic bytes only — the client-supplied content type and filename are ignored. */
    static void checkFormat(byte[] b) {
        boolean jpeg = startsWith(b, 0, (byte) 0xFF, (byte) 0xD8, (byte) 0xFF);
        boolean png = startsWith(b, 0, (byte) 0x89, (byte) 'P', (byte) 'N', (byte) 'G', (byte) 0x0D, (byte) 0x0A, (byte) 0x1A, (byte) 0x0A);
        boolean webp = ascii(b, 0, "RIFF") && ascii(b, 8, "WEBP");
        if (jpeg || png || webp) return;
        if (ascii(b, 4, "ftyp") && b.length >= 12) {
            String brand = new String(b, 8, 4, StandardCharsets.US_ASCII);
            if (brand.startsWith("hei") || brand.startsWith("hev") || brand.equals("mif1") || brand.equals("msf1")) {
                // EC21: HEIC accepted by the spec but we can't decode it in pure Java yet — clear code for the UI.
                throw new ApiException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "IMAGE_HEIC_UNSUPPORTED");
            }
        }
        throw new ApiException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "IMAGE_UNSUPPORTED_TYPE");
    }

    /**
     * Decodes with source subsampling so pixels in memory stay near 2x the target size: a 48 MP photo
     * for a 512px avatar is read as ~1 MP, not 190 MB of ARGB (EC19).
     */
    private static BufferedImage decode(byte[] input, int maxSide) {
        try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(input))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(in);
            if (!readers.hasNext()) throw invalid();
            ImageReader reader = readers.next();
            try {
                reader.setInput(in, true, true);
                // Check header dimensions before allocating pixels (decompression bombs, EC19).
                int w = reader.getWidth(0);
                int h = reader.getHeight(0);
                if (w > MAX_DECODE_SIDE || h > MAX_DECODE_SIDE || (long) w * h > MAX_PIXELS) {
                    throw new ApiException(HttpStatus.BAD_REQUEST, "IMAGE_DIMENSIONS_TOO_LARGE");
                }
                ImageReadParam param = reader.getDefaultReadParam();
                int step = Math.max(1, Math.max(w, h) / (2 * maxSide));
                param.setSourceSubsampling(step, step, 0, 0);
                return reader.read(0, param);
            } finally {
                reader.dispose();
            }
        } catch (IOException | RuntimeException e) {
            if (e instanceof ApiException api) throw api;
            throw invalid();
        }
    }

    static int exifOrientation(byte[] input) {
        try {
            var dir = ImageMetadataReader.readMetadata(new ByteArrayInputStream(input))
                    .getFirstDirectoryOfType(ExifIFD0Directory.class);
            return dir != null && dir.containsTag(ExifIFD0Directory.TAG_ORIENTATION)
                    ? dir.getInt(ExifIFD0Directory.TAG_ORIENTATION)
                    : 1;
        } catch (Exception e) {
            return 1; // unreadable metadata just means "no rotation"
        }
    }

    /** ponytail: rotations only (3/6/8 — what phones write); mirrored orientations 2/4/5/7 are ignored. */
    static BufferedImage applyExifOrientation(BufferedImage src, int orientation) {
        int w = src.getWidth();
        int h = src.getHeight();
        AffineTransform t = new AffineTransform();
        switch (orientation) {
            case 3 -> { t.translate(w, h); t.rotate(Math.PI); }
            case 6 -> { t.translate(h, 0); t.rotate(Math.PI / 2); }
            case 8 -> { t.translate(0, w); t.rotate(-Math.PI / 2); }
            default -> { return src; }
        }
        boolean swap = orientation != 3;
        BufferedImage out = new BufferedImage(swap ? h : w, swap ? w : h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.drawImage(src, t, null);
        g.dispose();
        return out;
    }

    /** Halving steps keep downscaling sharp without a library; always redraws into a fresh ARGB image. */
    static BufferedImage scaleDown(BufferedImage src, int maxSide) {
        BufferedImage img = src;
        double scale = Math.min(1.0, (double) maxSide / Math.max(src.getWidth(), src.getHeight()));
        int targetW = Math.max(1, (int) Math.round(src.getWidth() * scale));
        int targetH = Math.max(1, (int) Math.round(src.getHeight() * scale));
        do {
            int w = Math.max(targetW, img.getWidth() / 2);
            int h = Math.max(targetH, img.getHeight() / 2);
            if (img != src && w == img.getWidth() && h == img.getHeight()) break;
            BufferedImage next = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = next.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.drawImage(img, 0, 0, w, h, null);
            g.dispose();
            img = next;
        } while (img.getWidth() > targetW || img.getHeight() > targetH);
        return img;
    }

    private static byte[] encodeWebp(BufferedImage img) {
        ImageWriter writer = ImageIO.getImageWritersByMIMEType("image/webp").next();
        try (var bytes = new ByteArrayOutputStream(); var out = new MemoryCacheImageOutputStream(bytes)) {
            ImageWriteParam param = writer.getDefaultWriteParam();
            param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            param.setCompressionType(Arrays.stream(param.getCompressionTypes())
                    .filter(t -> t.equalsIgnoreCase("lossy")).findFirst().orElse(param.getCompressionTypes()[0]));
            param.setCompressionQuality(WEBP_QUALITY);
            writer.setOutput(out);
            writer.write(null, new IIOImage(img, null, null), param);
            out.flush();
            return bytes.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("WebP encoding failed", e);
        } finally {
            writer.dispose();
        }
    }

    private static ApiException invalid() {
        return new ApiException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "IMAGE_INVALID");
    }

    private static boolean startsWith(byte[] b, int offset, byte... prefix) {
        if (b.length < offset + prefix.length) return false;
        for (int i = 0; i < prefix.length; i++) if (b[offset + i] != prefix[i]) return false;
        return true;
    }

    private static boolean ascii(byte[] b, int offset, String s) {
        return startsWith(b, offset, s.getBytes(StandardCharsets.US_ASCII));
    }
}
