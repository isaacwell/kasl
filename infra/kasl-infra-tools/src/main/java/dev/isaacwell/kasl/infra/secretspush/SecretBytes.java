package dev.isaacwell.kasl.infra.secretspush;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Arrays;

/**
 * 비밀 값이 든 바이트를 담는 버퍼. {@code String}으로 바꾸지 않고, 늘릴 때 옛 배열을 0으로 덮고, 다 쓰면 {@link #close()}로 0으로 덮는다.
 * {@code ByteArrayOutputStream}·{@code BufferedReader}는 늘릴 때 옛 배열을 그대로 버리므로 쓰지 않는다. 남는 위험(같은 사용자 권한의 메모리 읽기는 JVM 옵션으로
 * 줄인다): GC가 옮긴 사본은 지울 수 없고, 서버로 보낼 때 쓰는 {@link Process#getOutputStream()}은 JDK의 {@code BufferedOutputStream}이라 버퍼보다 짧게
 * 쓴 base64 값은 그 내부 버퍼에 사본이 남는다(닫아도 0으로 덮지 않는다).
 */
final class SecretBytes implements AutoCloseable {

    private static final int INITIAL = 8192;

    private byte[] data;
    private int length;

    SecretBytes() {
        this(INITIAL);
    }

    SecretBytes(int capacity) {
        this.data = new byte[Math.max(capacity, 16)];
    }

    /** 스트림을 끝까지 읽는다. 읽는 데 쓴 작은 배열도 0으로 덮는다. */
    static SecretBytes read(InputStream in) {
        SecretBytes bytes = new SecretBytes();
        byte[] chunk = new byte[INITIAL];
        try {
            int read;
            while ((read = in.read(chunk)) != -1) {
                bytes.append(chunk, 0, read);
            }
        } catch (IOException e) {
            bytes.close();
            throw new UncheckedIOException(e);
        } finally {
            Arrays.fill(chunk, (byte) 0);
        }
        return bytes;
    }

    /** 바이트 하나를 더한다. */
    void append(byte value) {
        ensure(length + 1);
        data[length++] = value;
    }

    /** 배열의 일부를 더한다. */
    void append(byte[] source, int offset, int count) {
        ensure(length + count);
        System.arraycopy(source, offset, data, length, count);
        length += count;
    }

    /** 배열 전체를 더한다. */
    void append(byte[] source) {
        append(source, 0, source.length);
    }

    /** 담은 바이트 수. */
    int length() {
        return length;
    }

    /** 담은 바이트 하나. */
    byte at(int index) {
        if (index < 0 || index >= length) {
            throw new IndexOutOfBoundsException(index);
        }
        return data[index];
    }

    /** 속 배열(앞의 {@link #length()}바이트만 뜻이 있다). 바깥에서 고치지 않는다. */
    byte[] array() {
        return data;
    }

    /** 담은 바이트의 사본. 받은 쪽이 다 쓰면 0으로 덮는다. */
    byte[] copy() {
        return Arrays.copyOf(data, length);
    }

    /** 비우고 0으로 덮는다(배열은 다시 쓴다). */
    void reset() {
        Arrays.fill(data, 0, length, (byte) 0);
        length = 0;
    }

    /** 0으로 덮는다. 여러 번 불러도 된다. */
    void wipe() {
        Arrays.fill(data, (byte) 0);
        length = 0;
    }

    /** {@link #wipe()}. */
    @Override
    public void close() {
        wipe();
    }

    private void ensure(int needed) {
        if (needed <= data.length) {
            return;
        }
        int size = data.length;
        while (size < needed) {
            size = Math.multiplyExact(size, 2);
        }
        byte[] grown = Arrays.copyOf(data, size);
        Arrays.fill(data, (byte) 0);
        data = grown;
    }
}
