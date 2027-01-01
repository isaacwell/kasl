package dev.isaacwell.kasl.commerce.internal.restore;

import dev.isaacwell.kasl.replay.ReplayRecord;
import java.time.Instant;

/** 다시 적용 기록의 값을 읽는다. 값이 없거나 형식이 다르면 그 기록을 실패로 보고하게 예외를 던진다. */
public final class ReplayValues {

    private ReplayValues() {
    }

    /** 대상의 번호. */
    public static long target(ReplayRecord record) {
        return Long.parseLong(record.target()
                .id());
    }

    /** 문자열. */
    public static String text(ReplayRecord record, String key) {
        if (record.payload()
                .get(key) instanceof String text) {
            return text;
        }
        throw missing(record, key);
    }

    /** 숫자. */
    public static long number(ReplayRecord record, String key) {
        if (record.payload()
                .get(key) instanceof Number number) {
            return number.longValue();
        }
        throw missing(record, key);
    }

    /** 시각. */
    public static Instant instant(ReplayRecord record, String key) {
        return Instant.parse(text(record, key));
    }

    private static IllegalArgumentException missing(ReplayRecord record, String key) {
        return new IllegalArgumentException("다시 적용 기록 " + record.id() + "에 " + key + " 값이 없습니다");
    }
}
