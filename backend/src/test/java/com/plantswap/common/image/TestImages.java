package com.plantswap.common.image;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import javax.imageio.ImageIO;

/** Builds image fixtures in code, so the repo needs no binary test files. */
public final class TestImages {

    public static final double GPS_LAT_DEG = 23;

    private TestImages() {}

    public static byte[] png(int w, int h) {
        return encode(solid(w, h), "png");
    }

    public static byte[] jpeg(int w, int h) {
        return encode(solid(w, h), "jpg");
    }

    /** A w×h JPEG carrying EXIF Orientation and a GPS latitude (EC18 fixture). */
    public static byte[] jpegWithGpsAndOrientation(int w, int h, int orientation) {
        byte[] jpeg = jpeg(w, h);
        byte[] exif = exifSegment(orientation);
        byte[] out = new byte[jpeg.length + exif.length];
        out[0] = jpeg[0];
        out[1] = jpeg[1]; // SOI, then our APP1, then the rest of the original stream
        System.arraycopy(exif, 0, out, 2, exif.length);
        System.arraycopy(jpeg, 2, out, 2 + exif.length, jpeg.length - 2);
        return out;
    }

    private static byte[] exifSegment(int orientation) {
        // Little-endian TIFF: IFD0 {Orientation, GPS pointer} → GPS IFD {LatRef "N", Lat 23/1 46/1 0/1}
        ByteBuffer tiff = ByteBuffer.allocate(92).order(ByteOrder.LITTLE_ENDIAN);
        tiff.put((byte) 'I').put((byte) 'I').putShort((short) 42).putInt(8);
        tiff.putShort((short) 2);
        tiff.putShort((short) 0x0112).putShort((short) 3).putInt(1).putShort((short) orientation).putShort((short) 0);
        tiff.putShort((short) 0x8825).putShort((short) 4).putInt(1).putInt(38);
        tiff.putInt(0);
        tiff.putShort((short) 2); // GPS IFD @ 38
        tiff.putShort((short) 0x0001).putShort((short) 2).putInt(2).put((byte) 'N').put((byte) 0).putShort((short) 0);
        tiff.putShort((short) 0x0002).putShort((short) 5).putInt(3).putInt(68);
        tiff.putInt(0);
        tiff.putInt((int) GPS_LAT_DEG).putInt(1).putInt(46).putInt(1).putInt(0).putInt(1); // @ 68
        byte[] header = "Exif\0\0".getBytes(StandardCharsets.US_ASCII);
        int length = 2 + header.length + tiff.capacity();
        ByteBuffer seg = ByteBuffer.allocate(2 + length).order(ByteOrder.BIG_ENDIAN);
        seg.put((byte) 0xFF).put((byte) 0xE1).putShort((short) length).put(header).put(tiff.array());
        return seg.array();
    }

    private static BufferedImage solid(int w, int h) {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setColor(new Color(40, 140, 60));
        g.fillRect(0, 0, w, h);
        g.dispose();
        return img;
    }

    private static byte[] encode(BufferedImage img, String format) {
        try (var out = new ByteArrayOutputStream()) {
            ImageIO.write(img, format, out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
