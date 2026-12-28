package dev.isaacwell.kasl.files.internal;

import dev.isaacwell.kasl.files.ImageFormat;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.SeekableByteChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * 이미지 파일의 머리에서 읽은 값: 형식, 가로·세로, 부호화 방식.
 *
 * <p>
 * <b>앱은 픽셀을 디코딩하지 않는다.</b> 이 클래스는 바이트만 읽는다(이미지 라이브러리를 쓰지 않는다). 읽는 것은 JPEG와 PNG의 매직 바이트, JPEG의 프레임 머리(SOF)·첫 스캔 머리(SOS)와
 * EXIF의 방향 값, PNG의 {@code IHDR}뿐이다. imaging(imgproxy)에는 입력 형식을 제한하는 설정이 없으므로 <b>이 검사가 imaging을 지키는 경계</b>다: 여기서 값을 읽지
 * 못한 파일은 imaging에 넘기지 않는다.
 *
 * <p>
 * 받는 JPEG는 기본(SOF0), 확장 순차(SOF1), 점진적(SOF2)뿐이다. 무손실·계층·산술 부호화 JPEG는 받지 않는다(쓰이지 않는 형식이고 디코더의 드문 경로다). 잘린 파일과 틀린 표식은 읽지
 * 못한 것으로 본다.
 *
 * @param format
 *            형식
 * @param width
 *            머리에 적힌 가로(px). 방향을 바로잡기 전의 값이다
 * @param height
 *            머리에 적힌 세로(px)
 * @param progressive
 *            통째로 메모리에 올라가는 JPEG인지: 점진적 JPEG, 또는 성분마다 스캔을 나눈 순차 JPEG(첫 스캔의 성분 수가 프레임보다 적은 것). 화소 한도가 낮다
 * @param interlaced
 *            인터레이스 PNG인지. 받지 않는다
 * @param orientation
 *            EXIF의 방향 값(1~8). 없으면 1이다. 5~8이면 imaging이 방향을 바로잡을 때 가로와 세로가 바뀐다
 */
public record ImageHeader(ImageFormat format, int width, int height, boolean progressive, boolean interlaced,
        int orientation) {

    private static final byte[] PNG_SIGNATURE = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};

    private static final byte[] EXIF_PREFIX = {'E', 'x', 'i', 'f', 0, 0};

    /** JPEG에서 프레임 머리를 찾을 때까지 넘기는 구획의 최대 수. 정상 파일은 수십 개를 넘지 않는다. */
    private static final int MAX_SEGMENTS = 2000;

    private static final int MAX_EXIF_ENTRIES = 200;

    private static final int TAG_ORIENTATION = 0x0112;

    /**
     * 파일의 머리를 읽는다.
     *
     * @return JPEG나 PNG가 아니거나 머리를 읽을 수 없으면 빈 값
     */
    public static Optional<ImageHeader> read(Path file) throws IOException {
        try (SeekableByteChannel channel = Files.newByteChannel(file, StandardOpenOption.READ)) {
            return parse((position, length) -> readAt(channel, position, length));
        }
    }

    /**
     * 메모리에 있는 내용의 머리를 읽는다.
     *
     * @return JPEG나 PNG가 아니거나 머리를 읽을 수 없으면 빈 값
     */
    public static Optional<ImageHeader> parse(byte[] content) {
        try {
            return parse((position, length) -> {
                if (position >= content.length) {
                    return new byte[0];
                }
                int from = (int) position;
                return Arrays.copyOfRange(content, from, Math.min(content.length, from + length));
            });
        } catch (IOException e) {
            return Optional.empty();
        }
    }

    /**
     * 화소 수(가로 × 세로).
     */
    public long pixels() {
        return (long) width * height;
    }

    /**
     * 방향을 바로잡은 뒤의 가로(px). 화면에 보이는 가로다.
     */
    public int displayWidth() {
        return orientation >= 5 ? height : width;
    }

    /**
     * 방향을 바로잡은 뒤의 세로(px).
     */
    public int displayHeight() {
        return orientation >= 5 ? width : height;
    }

    @FunctionalInterface
    private interface Bytes {

        /** 그 위치에서 길이만큼 읽는다. 파일이 먼저 끝나면 읽은 만큼만 돌려준다. */
        byte[] at(long position, int length) throws IOException;
    }

    private static Optional<ImageHeader> parse(Bytes bytes) throws IOException {
        byte[] magic = bytes.at(0, PNG_SIGNATURE.length);
        if (magic.length >= 3 && u8(magic, 0) == 0xFF && u8(magic, 1) == 0xD8 && u8(magic, 2) == 0xFF) {
            return parseJpeg(bytes);
        }
        if (Arrays.equals(magic, PNG_SIGNATURE)) {
            return parsePng(bytes);
        }
        return Optional.empty();
    }

    private static Optional<ImageHeader> parseJpeg(Bytes bytes) throws IOException {
        long position = 2;
        int orientation = 1;
        boolean exifSeen = false;
        @Nullable
        Frame frame = null;
        for (int segment = 0; segment < MAX_SEGMENTS; segment++) {
            byte[] head = bytes.at(position, 4);
            if (head.length < 2 || u8(head, 0) != 0xFF) {
                return Optional.empty();
            }
            int marker = u8(head, 1);
            if (marker == 0xFF) {
                // 채움 바이트
                position += 1;
                continue;
            }
            if (marker == 0x01 || (marker >= 0xD0 && marker <= 0xD7)) {
                // 길이가 없는 표식
                position += 2;
                continue;
            }
            if (marker == 0x00 || marker == 0xD8 || marker == 0xD9 || (marker == 0xDA && frame == null)) {
                // 프레임 머리 없이 압축 자료가 시작되거나, 첫 스캔 머리 없이 끝났다.
                return Optional.empty();
            }
            if (head.length < 4) {
                return Optional.empty();
            }
            int length = u16(head, 2);
            if (length < 2) {
                return Optional.empty();
            }
            if (marker == 0xDA && frame != null) {
                return scan(bytes, position, length, frame, orientation);
            }
            if (isFrame(marker)) {
                if (frame != null) {
                    // 첫 스캔 앞에 프레임 머리가 또 있다.
                    return Optional.empty();
                }
                Optional<Frame> parsed = parseFrame(bytes, position, marker, length);
                if (parsed.isEmpty()) {
                    return Optional.empty();
                }
                frame = parsed.get();
                if (frame.progressive() || frame.components() == 1) {
                    // 점진적 JPEG는 이미 통째로 올라가는 쪽이고, 성분이 하나인 순차 JPEG는 스캔이 하나뿐이다.
                    return Optional.of(frame.header(frame.progressive(), orientation));
                }
                position += 2 + (long) length;
                continue;
            }
            if (marker == 0xE1 && !exifSeen) {
                byte[] body = bytes.at(position + 4, length - 2);
                if (startsWith(body, EXIF_PREFIX)) {
                    exifSeen = true;
                    orientation = exifOrientation(body);
                }
            }
            position += 2 + (long) length;
        }
        return Optional.empty();
    }

    /** SOF0~SOF15 가운데 프레임 머리인 것(DHT, JPG, DAC 제외). */
    private static boolean isFrame(int marker) {
        return marker >= 0xC0 && marker <= 0xCF && marker != 0xC4 && marker != 0xC8 && marker != 0xCC;
    }

    /** 프레임 머리(SOF)에서 읽은 값. */
    private record Frame(int width, int height, int components, boolean progressive) {

        ImageHeader header(boolean buffered, int orientation) {
            return new ImageHeader(ImageFormat.JPEG, width, height, buffered, false, orientation);
        }
    }

    private static Optional<Frame> parseFrame(Bytes bytes, long position, int marker, int length)
            throws IOException {
        if (marker != 0xC0 && marker != 0xC1 && marker != 0xC2) {
            return Optional.empty();
        }
        byte[] frame = bytes.at(position + 4, 6);
        if (length < 8 || frame.length < 6) {
            return Optional.empty();
        }
        int height = u16(frame, 1);
        int width = u16(frame, 3);
        int components = u8(frame, 5);
        if (width == 0 || height == 0 || components == 0 || length != 8 + 3 * components) {
            return Optional.empty();
        }
        return Optional.of(new Frame(width, height, components, marker == 0xC2));
    }

    /**
     * 순차 JPEG의 첫 스캔 머리(SOS)에서 성분 수를 읽는다. 첫 스캔이 프레임의 모든 성분을 담지 않으면 스캔이 여럿이고, 디코더는 점진적 JPEG처럼 계수 전체를 메모리에 둔다.
     */
    private static Optional<ImageHeader> scan(Bytes bytes, long position, int length, Frame frame, int orientation)
            throws IOException {
        byte[] scan = bytes.at(position + 4, 1);
        if (scan.length < 1) {
            return Optional.empty();
        }
        int components = u8(scan, 0);
        if (components == 0 || components > frame.components() || length != 6 + 2 * components) {
            return Optional.empty();
        }
        return Optional.of(frame.header(components < frame.components(), orientation));
    }

    /** EXIF(TIFF 구조)의 첫 목록에서 방향 값을 찾는다. 없거나 이상하면 1이다. */
    private static int exifOrientation(byte[] body) {
        int tiff = EXIF_PREFIX.length;
        if (body.length < tiff + 8) {
            return 1;
        }
        boolean little;
        if (body[tiff] == 'I' && body[tiff + 1] == 'I') {
            little = true;
        } else if (body[tiff] == 'M' && body[tiff + 1] == 'M') {
            little = false;
        } else {
            return 1;
        }
        if (u16(body, tiff + 2, little) != 42) {
            return 1;
        }
        long directory = tiff + u32(body, tiff + 4, little);
        if (directory + 2 > body.length) {
            return 1;
        }
        int entries = Math.min(u16(body, (int) directory, little), MAX_EXIF_ENTRIES);
        for (int index = 0; index < entries; index++) {
            long entry = directory + 2 + 12L * index;
            if (entry + 12 > body.length) {
                return 1;
            }
            int offset = (int) entry;
            if (u16(body, offset, little) == TAG_ORIENTATION) {
                int type = u16(body, offset + 2, little);
                long count = u32(body, offset + 4, little);
                int value = u16(body, offset + 8, little);
                return type == 3 && count == 1 && value >= 1 && value <= 8 ? value : 1;
            }
        }
        return 1;
    }

    private static Optional<ImageHeader> parsePng(Bytes bytes) throws IOException {
        // 길이(4) + "IHDR"(4) + 가로(4) + 세로(4) + 깊이, 색, 압축, 필터, 인터레이스(각 1)
        byte[] chunk = bytes.at(PNG_SIGNATURE.length, 21);
        if (chunk.length < 21 || u32(chunk, 0, false) != 13 || chunk[4] != 'I' || chunk[5] != 'H' || chunk[6] != 'D'
                || chunk[7] != 'R') {
            return Optional.empty();
        }
        long width = u32(chunk, 8, false);
        long height = u32(chunk, 12, false);
        int interlace = u8(chunk, 20);
        if (width == 0 || height == 0 || width > Integer.MAX_VALUE || height > Integer.MAX_VALUE || interlace > 1) {
            return Optional.empty();
        }
        return Optional.of(new ImageHeader(ImageFormat.PNG, (int) width, (int) height, false, interlace == 1, 1));
    }

    private static byte[] readAt(SeekableByteChannel channel, long position, int length) throws IOException {
        if (length <= 0 || position >= channel.size()) {
            return new byte[0];
        }
        ByteBuffer buffer = ByteBuffer.allocate(length);
        channel.position(position);
        while (buffer.hasRemaining()) {
            if (channel.read(buffer) < 0) {
                break;
            }
        }
        return Arrays.copyOf(buffer.array(), buffer.position());
    }

    private static boolean startsWith(byte[] bytes, byte[] prefix) {
        return bytes.length >= prefix.length && Arrays.equals(bytes, 0, prefix.length, prefix, 0, prefix.length);
    }

    private static int u8(byte[] bytes, int index) {
        return bytes[index] & 0xFF;
    }

    private static int u16(byte[] bytes, int index) {
        return (u8(bytes, index) << 8) | u8(bytes, index + 1);
    }

    private static int u16(byte[] bytes, int index, boolean little) {
        return little ? (u8(bytes, index + 1) << 8) | u8(bytes, index) : u16(bytes, index);
    }

    private static long u32(byte[] bytes, int index, boolean little) {
        long value = 0;
        for (int offset = 0; offset < 4; offset++) {
            int position = little ? index + 3 - offset : index + offset;
            value = (value << 8) | u8(bytes, position);
        }
        return value;
    }
}
