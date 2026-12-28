package dev.isaacwell.kasl.publishing;

import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * 공개 상태를 바꾸는 요청. 기능의 관리자 API({@code POST /api/admin/<기능>/{id}/status})가 본문으로 받아 {@link Publishing#apply}에 넘긴다.
 *
 * @param status
 *            바꿀 상태
 * @param publishAt
 *            {@code SCHEDULED}일 때 공개할 시각(지금보다 뒤). 다른 상태에서는 보지 않는다
 * @param version
 *            화면이 읽은 글의 버전. 그사이 다른 사람이 고쳤으면 409다
 */
public record PublishStatusRequest(@NotNull PublishStatus status, @Nullable Instant publishAt, long version) {
}
