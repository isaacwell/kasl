package dev.isaacwell.kasl.settings;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * 설정 한 칸(키와 언어)의 저장 상태. 편집 화면이 쓴다.
 *
 * @param value
 *            지금 값. 저장된 값이 없으면 키의 기본값
 * @param stored
 *            이 칸에 저장된 값이 있는지
 * @param version
 *            버전. 저장된 값이 없으면 0
 * @param updatedAt
 *            마지막으로 바꾼 시각
 * @param updatedBy
 *            마지막으로 바꾼 관리자 계정의 id
 * @param <T>
 *            값의 타입
 */
public record SettingValue<T>(T value, boolean stored, long version, @Nullable Instant updatedAt,
        @Nullable Long updatedBy) {
}
