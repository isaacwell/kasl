package dev.isaacwell.kasl.test;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.zip.CRC32;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.MemoryCacheImageOutputStream;

/**
 * 테스트 이미지를 만드는 도우미. 테스트가 올릴 JPEG·PNG를 코드로 만든다(저장소에 이미지 파일을 두지 않는다).
 *
 * <p>
 * 그림은 네 구역으로 나뉜다: 왼쪽 위 빨강, 오른쪽 위 초록, 왼쪽 아래 파랑, 오른쪽 아래 흰색. 방향을 바로잡았는지, 어디를 잘랐는지를 결과의 화소 색으로 확인할 수 있다.
 *
 * <p>
 * 운영 코드는 이미지를 디코딩하지 않는다. 여기서 {@code ImageIO}를 쓰는 것은 테스트 이미지를 <b>만들고</b> imaging의 결과를 <b>확인하기</b> 위해서다. 화소 한도를 넘는 큰 이미지는
 * 메모리에 그리지 않고 머리만 있는 파일로 만든다({@link #jpegHeaderOnly}, {@link #pngHeaderOnly}): 그런 파일은 머리 검사에서 거부되므로 내용이 필요 없다.
 */
public final class TestImages {

    /** EXIF의 제조사 항목에 넣는 글자. 결과에 이 글자가 남아 있으면 메타데이터가 지워지지 않은 것이다. */
    public static final String EXIF_MAKE = "KASL-TEST-CAMERA";

    /** EXIF 첫 목록에서 GPS 정보의 위치를 가리키는 항목. */
    public static final int EXIF_TAG_GPS = 0x8825;

    /** EXIF의 방향 항목. */
    public static final int EXIF_TAG_ORIENTATION = 0x0112;

    private static final int EXIF_TAG_MAKE = 0x010F;

    private static final byte[] PNG_SIGNATURE = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};

    private TestImages() {
    }

    /**
     * 일반(기본 방식) JPEG.
     */
    public static byte[] jpeg(int width, int height) {
        return encode(draw(width, height, false), "jpeg", false);
    }

    /**
     * 점진적 JPEG. 화소 한도가 낮다(1,600만).
     */
    public static byte[] progressiveJpeg(int width, int height) {
        return encode(draw(width, height, false), "jpeg", true);
    }

    /**
     * EXIF가 든 JPEG: 방향 값, 제조사({@link #EXIF_MAKE}), 위치 정보(GPS). 머리의 가로·세로는 돌리기 전의 값이다.
     *
     * @param orientation
     *            EXIF의 방향 값(1~8). 6이면 시계 방향으로 90도 돌려 보여야 한다
     */
    public static byte[] jpegWithExif(int width, int height, int orientation) {
        byte[] plain = jpeg(width, height);
        byte[] exif = exifSegment(orientation);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        // SOI 바로 뒤에 APP1을 끼운다.
        bytes.write(plain, 0, 2);
        bytes.writeBytes(exif);
        bytes.write(plain, 2, plain.length - 2);
        return bytes.toByteArray();
    }

    /**
     * 일반 PNG(투명도 없음).
     */
    public static byte[] png(int width, int height) {
        return encode(draw(width, height, false), "png", false);
    }

    /**
     * 투명도가 있는 PNG. 오른쪽 아래 구역이 완전히 투명하다.
     */
    public static byte[] pngWithAlpha(int width, int height) {
        return encode(draw(width, height, true), "png", false);
    }

    /**
     * 인터레이스(Adam7) PNG. 받지 않는 형식이다.
     */
    public static byte[] interlacedPng(int width, int height) {
        return encode(draw(width, height, false), "png", true);
    }

    /**
     * 머리만 있는 JPEG. 가로·세로와 부호화 방식은 읽히지만 그림은 없다. 화소 한도를 넘는 원본의 거부를 테스트할 때 쓴다.
     */
    public static byte[] jpegHeaderOnly(int width, int height, boolean progressive) {
        ByteBuffer bytes = ByteBuffer.allocate(64);
        bytes.put((byte) 0xFF)
                .put((byte) 0xD8);
        // APP0 (JFIF)
        bytes.put((byte) 0xFF)
                .put((byte) 0xE0)
                .putShort((short) 16)
                .put("JFIF\0".getBytes(StandardCharsets.US_ASCII))
                .put(new byte[]{1, 1, 0, 0, 1, 0, 1, 0, 0});
        // SOF0 또는 SOF2
        bytes.put((byte) 0xFF)
                .put((byte) (progressive ? 0xC2 : 0xC0))
                .putShort((short) 11)
                .put((byte) 8)
                .putShort((short) height)
                .putShort((short) width)
                .put(new byte[]{1, 1, 0x11, 0});
        bytes.put((byte) 0xFF)
                .put((byte) 0xD9);
        byte[] result = new byte[bytes.position()];
        bytes.flip()
                .get(result);
        return result;
    }

    /**
     * 머리만 있는 PNG({@code IHDR}과 {@code IEND}).
     */
    public static byte[] pngHeaderOnly(int width, int height, boolean interlaced) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        bytes.writeBytes(PNG_SIGNATURE);
        ByteBuffer header = ByteBuffer.allocate(13);
        header.putInt(width)
                .putInt(height)
                .put(new byte[]{8, 2, 0, 0, (byte) (interlaced ? 1 : 0)});
        writeChunk(bytes, "IHDR", header.array());
        writeChunk(bytes, "IEND", new byte[0]);
        return bytes.toByteArray();
    }

    /**
     * 이미지를 디코딩한다. imaging의 결과를 확인할 때 쓴다.
     *
     * @throws IllegalArgumentException
     *             읽을 수 없는 이미지일 때
     */
    public static BufferedImage decode(byte[] content) {
        try {
            BufferedImage image = ImageIO.read(new ByteArrayInputStream(content));
            if (image == null) {
                throw new IllegalArgumentException("읽을 수 없는 이미지입니다");
            }
            return image;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * 그 화소가 어느 구역의 색에 가까운지: {@code red}, {@code green}, {@code blue}, {@code white}, 투명하면 {@code transparent}, 그 밖이면
     * {@code other}. JPEG의 손실을 감안해 넉넉하게 본다.
     */
    public static String colorAt(BufferedImage image, int x, int y) {
        int argb = image.getRGB(x, y);
        int alpha = (argb >>> 24) & 0xFF;
        int red = (argb >> 16) & 0xFF;
        int green = (argb >> 8) & 0xFF;
        int blue = argb & 0xFF;
        if (alpha < 64) {
            return "transparent";
        }
        if (red > 180 && green > 180 && blue > 180) {
            return "white";
        }
        if (red > 150 && green < 110 && blue < 110) {
            return "red";
        }
        if (green > 150 && red < 110 && blue < 110) {
            return "green";
        }
        if (blue > 150 && red < 110 && green < 110) {
            return "blue";
        }
        return "other";
    }

    /**
     * JPEG의 EXIF 첫 목록에 있는 항목 번호들. EXIF가 없으면 빈 집합이다. 위치 정보({@link #EXIF_TAG_GPS})가 지워졌는지 확인할 때 쓴다.
     */
    public static Set<Integer> exifTags(byte[] jpeg) {
        Set<Integer> tags = new LinkedHashSet<>();
        int position = 2;
        while (position + 4 <= jpeg.length && (jpeg[position] & 0xFF) == 0xFF) {
            int marker = jpeg[position + 1] & 0xFF;
            if (marker == 0xDA || marker == 0xD9) {
                break;
            }
            int length = ((jpeg[position + 2] & 0xFF) << 8) | (jpeg[position + 3] & 0xFF);
            if (marker == 0xE1 && length >= 16 && jpeg[position + 4] == 'E' && jpeg[position + 5] == 'x') {
                int tiff = position + 10;
                ByteBuffer buffer = ByteBuffer.wrap(jpeg, tiff, Math.min(length - 8, jpeg.length - tiff))
                        .slice();
                buffer.order(buffer.get(0) == 'I' ? ByteOrder.LITTLE_ENDIAN : ByteOrder.BIG_ENDIAN);
                int directory = buffer.getInt(4);
                int count = buffer.getShort(directory) & 0xFFFF;
                for (int index = 0; index < count; index++) {
                    tags.add(buffer.getShort(directory + 2 + 12 * index) & 0xFFFF);
                }
            }
            position += 2 + length;
        }
        return tags;
    }

    private static BufferedImage draw(int width, int height, boolean alpha) {
        BufferedImage image = new BufferedImage(width, height,
                alpha ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        try {
            int halfWidth = width / 2;
            int halfHeight = height / 2;
            graphics.setColor(Color.RED);
            graphics.fillRect(0, 0, halfWidth, halfHeight);
            graphics.setColor(Color.GREEN);
            graphics.fillRect(halfWidth, 0, width - halfWidth, halfHeight);
            graphics.setColor(Color.BLUE);
            graphics.fillRect(0, halfHeight, halfWidth, height - halfHeight);
            if (!alpha) {
                graphics.setColor(Color.WHITE);
                graphics.fillRect(halfWidth, halfHeight, width - halfWidth, height - halfHeight);
            }
        } finally {
            graphics.dispose();
        }
        return image;
    }

    private static byte[] encode(BufferedImage image, String format, boolean progressive) {
        ImageWriter writer = ImageIO.getImageWritersByFormatName(format)
                .next();
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (MemoryCacheImageOutputStream output = new MemoryCacheImageOutputStream(bytes)) {
            ImageWriteParam param = writer.getDefaultWriteParam();
            if (progressive) {
                param.setProgressiveMode(ImageWriteParam.MODE_DEFAULT);
            }
            writer.setOutput(output);
            writer.write(null, new IIOImage(image, null, null), param);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            writer.dispose();
        }
        return bytes.toByteArray();
    }

    /** EXIF APP1 구획: 방향, 제조사, GPS(위도·경도). TIFF는 큰 끝(MM) 순서로 쓴다. */
    private static byte[] exifSegment(int orientation) {
        byte[] make = (EXIF_MAKE + "\0").getBytes(StandardCharsets.US_ASCII);
        // 첫 목록: 항목 3개(2 + 3*12 + 4 = 42바이트), 위치 8에서 시작
        int makeOffset = 8 + 42;
        int gpsOffset = makeOffset + make.length + (make.length % 2);
        // GPS 목록: 항목 4개(2 + 4*12 + 4 = 54바이트), 그 뒤에 유리수 값 둘(24바이트씩)
        int latitudeOffset = gpsOffset + 54;
        int longitudeOffset = latitudeOffset + 24;
        ByteBuffer tiff = ByteBuffer.allocate(longitudeOffset + 24);
        tiff.put((byte) 'M')
                .put((byte) 'M')
                .putShort((short) 42)
                .putInt(8);
        tiff.putShort((short) 3);
        entry(tiff, EXIF_TAG_MAKE, 2, make.length, makeOffset);
        tiff.putShort((short) EXIF_TAG_ORIENTATION)
                .putShort((short) 3)
                .putInt(1)
                .putShort((short) orientation)
                .putShort((short) 0);
        entry(tiff, EXIF_TAG_GPS, 4, 1, gpsOffset);
        tiff.putInt(0);
        tiff.position(makeOffset);
        tiff.put(make);
        tiff.position(gpsOffset);
        tiff.putShort((short) 4);
        // 위도 기준(N), 위도, 경도 기준(E), 경도
        tiff.putShort((short) 1)
                .putShort((short) 2)
                .putInt(2)
                .put(new byte[]{'N', 0, 0, 0});
        entry(tiff, 2, 5, 3, latitudeOffset);
        tiff.putShort((short) 3)
                .putShort((short) 2)
                .putInt(2)
                .put(new byte[]{'E', 0, 0, 0});
        entry(tiff, 4, 5, 3, longitudeOffset);
        tiff.putInt(0);
        tiff.position(latitudeOffset);
        for (int value : new int[]{37, 1, 33, 1, 59, 1, 126, 1, 58, 1, 40, 1}) {
            tiff.putInt(value);
        }
        ByteBuffer segment = ByteBuffer.allocate(4 + 6 + tiff.capacity());
        segment.put((byte) 0xFF)
                .put((byte) 0xE1)
                .putShort((short) (2 + 6 + tiff.capacity()))
                .put(new byte[]{'E', 'x', 'i', 'f', 0, 0})
                .put(tiff.array());
        return segment.array();
    }

    private static void entry(ByteBuffer tiff, int tag, int type, int count, int offset) {
        tiff.putShort((short) tag)
                .putShort((short) type)
                .putInt(count)
                .putInt(offset);
    }

    private static void writeChunk(ByteArrayOutputStream bytes, String type, byte[] data) {
        byte[] name = type.getBytes(StandardCharsets.US_ASCII);
        CRC32 crc = new CRC32();
        crc.update(name);
        crc.update(data);
        ByteBuffer chunk = ByteBuffer.allocate(12 + data.length);
        chunk.putInt(data.length)
                .put(name)
                .put(data)
                .putInt((int) crc.getValue());
        bytes.writeBytes(chunk.array());
    }
}
