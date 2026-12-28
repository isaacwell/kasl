package dev.isaacwell.kasl.devtools.site.upgradecheck;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import org.jspecify.annotations.Nullable;

/**
 * tar(ustar) 파일에서 파일 하나를 찾는다. npm 패키지(.tgz, {@code npm pack})만 읽으면 되므로 일반 파일과 ustar의 prefix 필드(접두어)만
 * 다룬다(commons-compress를 사이트에 내보내는 이 모듈에 들이지 않는다).
 */
final class TarEntries {

    private static final int BLOCK = 512;

    private TarEntries() {
    }

    /** 이름이 {@code name}인 파일의 내용. 없으면 null. */
    static byte @Nullable [] find(InputStream in, String name) throws IOException {
        byte[] header = new byte[BLOCK];
        while (readFully(in, header)) {
            if (isZero(header)) {
                return null;
            }
            String entry = text(header, 0, 100);
            String prefix = text(header, 345, 155);
            if (!prefix.isEmpty()) {
                entry = prefix + "/" + entry;
            }
            String sizeText = text(header, 124, 12).strip();
            long size = sizeText.isEmpty() ? 0 : Long.parseLong(sizeText, 8);
            char type = (char) header[156];
            long padded = (size + BLOCK - 1) / BLOCK * BLOCK;
            if ((type == '0' || type == 0) && entry.equals(name)) {
                byte[] content = in.readNBytes((int) size);
                in.skipNBytes(padded - size);
                return content;
            }
            in.skipNBytes(padded);
        }
        return null;
    }

    private static boolean readFully(InputStream in, byte[] buffer) throws IOException {
        int read = in.readNBytes(buffer, 0, buffer.length);
        return read == buffer.length;
    }

    private static boolean isZero(byte[] block) {
        for (byte b : block) {
            if (b != 0) {
                return false;
            }
        }
        return true;
    }

    private static String text(byte[] block, int offset, int length) {
        int end = offset;
        while (end < offset + length && block[end] != 0) {
            end++;
        }
        return new String(block, offset, end - offset, StandardCharsets.UTF_8);
    }
}
