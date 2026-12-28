package dev.isaacwell.kasl.newsite;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;

import org.jspecify.annotations.Nullable;

/**
 * 표준 입력({@link System#in})을 글로 읽을 문자셋.
 *
 * <p>
 * JDK 25부터 {@code stdin.encoding} 시스템 속성이 표준 입력의 문자셋을 알린다({@link System#in}의 설명이 이 속성으로 읽으라고 한다).
 * <ul>
 * <li>콘솔이면 콘솔의 입력 코드 페이지다(한국어 Windows는 MS949, {@code chcp 65001}이면 UTF-8).
 * <li>파이프·파일이면 OS의 기본 문자셋({@code native.encoding})이다(Windows는 ANSI 코드 페이지, 리눅스·macOS는 UTF-8). 그래서 다른 프로그램이 표준 입력에
 * UTF-8로 써 넣으려면 이 생성기를 {@code -Dstdin.encoding=UTF-8}로 실행해야 한다.
 * </ul>
 * 속성이 없거나 모르는 이름이면 {@code native.encoding}, 그것도 안 되면 UTF-8이다.
 */
final class StdinCharset {

    private StdinCharset() {
    }

    /** 이 JVM의 표준 입력 문자셋. */
    static Charset current() {
        return choose(System.getProperty("stdin.encoding"), System.getProperty("native.encoding"));
    }

    /**
     * 속성 값으로 고른다.
     *
     * @param stdinEncoding
     *            {@code stdin.encoding}의 값
     * @param nativeEncoding
     *            {@code native.encoding}의 값
     */
    static Charset choose(@Nullable String stdinEncoding, @Nullable String nativeEncoding) {
        Charset stdin = supported(stdinEncoding);
        if (stdin != null) {
            return stdin;
        }
        Charset nativeCharset = supported(nativeEncoding);
        return nativeCharset != null ? nativeCharset : StandardCharsets.UTF_8;
    }

    private static @Nullable Charset supported(@Nullable String name) {
        if (name == null || name.isBlank()) {
            return null;
        }
        try {
            return Charset.forName(name);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
