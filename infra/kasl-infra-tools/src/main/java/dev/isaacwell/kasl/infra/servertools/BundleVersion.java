package dev.isaacwell.kasl.infra.servertools;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.GZIPInputStream;

import org.jspecify.annotations.Nullable;

/**
 * 서버 도구 번들({@code kasl-infra-server.tar.gz})의 {@code kasl-infra-server/share/VERSION}을 읽는다. 확인 전에 보낼 번들의 버전을 보여 준다. 번들은
 * {@code ./kasl-repo build server-tools}가 만든 ustar(긴 이름은 PAX 머리)다. 머리의 이름 칸과 크기 칸만 보면 되어 tar 라이브러리 없이 읽는다.
 */
final class BundleVersion {

    static final String ENTRY = "kasl-infra-server/share/VERSION";

    private static final int BLOCK = 512;

    private BundleVersion() {
    }

    /** 번들의 {@code VERSION} 내용. 번들이 아니거나 그 항목이 없으면 null. */
    static @Nullable String read(Path bundle) {
        return read(bundle, ENTRY);
    }

    /** 번들 안 파일 하나의 글. 번들이 아니거나 그 파일이 없으면 null. */
    static @Nullable String read(Path bundle, String entry) {
        try (InputStream file = Files.newInputStream(bundle);
                InputStream in = new GZIPInputStream(new BufferedInputStream(file))) {
            byte[] header = new byte[BLOCK];
            while (in.readNBytes(header, 0, BLOCK) == BLOCK) {
                if (header[0] == 0) {
                    // 끝 표시(빈 블록)
                    return null;
                }
                String name = field(header, 0, 100);
                String prefix = field(header, 345, 155);
                String fullName = prefix.isEmpty() ? name : prefix + "/" + name;
                String sizeField = field(header, 124, 12).strip();
                long size = sizeField.isEmpty() ? 0 : Long.parseLong(sizeField, 8);
                long padded = (size + BLOCK - 1) / BLOCK * BLOCK;
                if (fullName.equals(entry)) {
                    byte[] content = in.readNBytes((int) size);
                    return new String(content, StandardCharsets.UTF_8);
                }
                in.skipNBytes(padded);
            }
            return null;
        } catch (IOException | NumberFormatException e) {
            return null;
        }
    }

    private static String field(byte[] header, int offset, int length) {
        int end = offset;
        while (end < offset + length && header[end] != 0) {
            end++;
        }
        return new String(header, offset, end - offset, StandardCharsets.UTF_8);
    }
}
