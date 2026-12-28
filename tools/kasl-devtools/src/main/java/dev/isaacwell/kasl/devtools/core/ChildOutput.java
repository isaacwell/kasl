package dev.isaacwell.kasl.devtools.core;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * 하위 프로세스가 낸 출력(파이프로 모은 것, 기록 파일에 붙은 것)을 글로 읽는다.
 *
 * <p>
 * 하위 프로세스마다 문자셋이 다르다. podman·node·npm·git은 늘 UTF-8로 쓴다. Java는 출력이 콘솔이 아니면 OS의 기본 문자셋({@code native.encoding})으로
 * 쓰고({@code -Dstdout.encoding}을 주지 않았을 때), 한국어 Windows에서 그것은 MS949다. cmd의 내장 명령도 콘솔 코드 페이지로 쓴다. 리눅스·macOS의 기본 문자셋은
 * UTF-8이다.
 *
 * <p>
 * 그래서 줄마다 먼저 UTF-8로 읽고, UTF-8로 맞지 않는 줄만 Windows에서는 기본 문자셋으로 읽는다. MS949로 쓴 한글 줄이 우연히 올바른 UTF-8이 되는 일은 사실상 없어, 두 가지가 섞인
 * 기록도 줄마다 바르게 읽힌다. 리눅스·macOS는 UTF-8로만 읽는다(깨진 바이트는 U+FFFD). 줄은 바이트 {@code \n}에서 나눈다: UTF-8과 MS949 모두 이 바이트가 다른 글자의 일부로
 * 나오지 않는다.
 */
public final class ChildOutput {

    private static final Charset FALLBACK = Os.isWindows() ? nativeCharset() : StandardCharsets.UTF_8;

    private ChildOutput() {
    }

    /** 하위 프로세스의 출력을 글로. 줄마다 UTF-8, 아니면 이 OS의 기본 문자셋(Windows만, 리눅스·macOS는 UTF-8). */
    public static String decode(byte[] bytes) {
        return decode(bytes, FALLBACK);
    }

    /**
     * 하위 프로세스의 출력을 받은 기록 파일의 줄들({@link Files#readAllLines}처럼 {@code \n}·{@code \r\n}·{@code \r}에서 나눈다). 줄마다
     * {@link #decode(byte[])}로 읽는다: {@code readAllLines(…, UTF_8)}은 Windows의 MS949 줄에서 예외를 던진다.
     */
    public static List<String> readLines(Path file) throws IOException {
        return readLines(file, FALLBACK);
    }

    /** {@link #readLines(Path)}. {@code fallback}은 {@link #decode(byte[], Charset)}와 같다. */
    public static List<String> readLines(Path file, Charset fallback) throws IOException {
        return decode(Files.readAllBytes(file), fallback).lines()
                .toList();
    }

    /**
     * 하위 프로세스의 출력을 글로. 줄마다 UTF-8, 아니면 {@code fallback}.
     *
     * @param fallback
     *            UTF-8로 맞지 않는 줄을 읽을 문자셋. 테스트가 Windows의 MS949를 흉내 낼 때 준다(OS와 상관없이)
     */
    public static String decode(byte[] bytes, Charset fallback) {
        StringBuilder text = new StringBuilder(bytes.length);
        CharsetDecoder utf8 = StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT);
        int start = 0;
        while (start < bytes.length) {
            int end = start;
            while (end < bytes.length && bytes[end] != '\n') {
                end++;
            }
            if (end < bytes.length) {
                // 줄바꿈까지 넣는다
                end++;
            }
            try {
                text.append(utf8.decode(ByteBuffer.wrap(bytes, start, end - start)));
            } catch (CharacterCodingException e) {
                text.append(new String(bytes, start, end - start, fallback));
            }
            start = end;
        }
        return text.toString();
    }

    private static Charset nativeCharset() {
        try {
            return Charset.forName(System.getProperty("native.encoding", ""));
        } catch (IllegalArgumentException e) {
            return Charset.defaultCharset();
        }
    }
}
