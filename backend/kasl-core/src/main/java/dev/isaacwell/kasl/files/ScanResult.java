package dev.isaacwell.kasl.files;

import org.jspecify.annotations.Nullable;

/**
 * 악성프로그램 검사의 결과.
 *
 * @param status
 *            결과
 * @param signature
 *            탐지 이름(예: {@code Win.Test.EICAR_HDB-1}, {@code Heuristics.Encrypted.PDF}). 탐지나 검사할 수 없는 파일일 때만 있다
 * @param reason
 *            검사 불가의 이유(개발자용, 로그에만 쓴다). 그 밖에는 {@code null}
 */
public record ScanResult(Status status, @Nullable String signature, @Nullable String reason) {

    /**
     * 검사 결과의 종류.
     */
    public enum Status {

        /** 깨끗하다. 저장해도 된다. */
        CLEAN,

        /** 탐지됐다. 저장하지 않고 감사 로그와 운영 알림 메일을 남긴다. */
        INFECTED,

        /** 검사할 수 없는 파일이다: 암호가 걸렸거나 압축·크기·중첩 한도를 넘는다. 저장하지 않는다. */
        UNSCANNABLE,

        /** 검사 불가: 검사기가 응답하지 않거나 스트림 한도를 넘었다. 검사 없이 저장하지 않는다. */
        UNAVAILABLE
    }

    /**
     * 깨끗하다.
     */
    public static ScanResult clean() {
        return new ScanResult(Status.CLEAN, null, null);
    }

    /**
     * 탐지됐다.
     */
    public static ScanResult infected(String signature) {
        return new ScanResult(Status.INFECTED, signature, null);
    }

    /**
     * 검사할 수 없는 파일이다.
     */
    public static ScanResult unscannable(String signature) {
        return new ScanResult(Status.UNSCANNABLE, signature, null);
    }

    /**
     * 검사 불가.
     */
    public static ScanResult unavailable(String reason) {
        return new ScanResult(Status.UNAVAILABLE, null, reason);
    }
}
