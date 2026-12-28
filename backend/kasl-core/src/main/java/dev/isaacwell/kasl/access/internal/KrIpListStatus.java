package dev.isaacwell.kasl.access.internal;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * 앱이 지금 쓰고 있는 국내 IP 목록의 상태.
 *
 * @param configured
 *            파일 경로를 설정했는지
 * @param available
 *            판정에 쓸 목록이 있는지. 없으면 "관리자 접속은 국내 IP만" 규칙을 적용하지 않는다
 * @param ipv4Ranges
 *            IPv4 대역 수(겹치는 대역을 합친 뒤)
 * @param ipv6Ranges
 *            IPv6 대역 수
 * @param loadedAt
 *            앱이 지금 쓰는 목록을 읽은 시각. 없으면 {@code null}
 * @param fileModifiedAt
 *            지금 쓰는 목록 파일의 수정 시각. 없으면 {@code null}
 * @param problem
 *            가장 최근에 파일을 확인했을 때의 문제. 없으면 {@code null}. 목록이 있는데 문제도 있으면(새 파일이 깨졌음) 앞서 읽은 목록을 계속 쓰는 중이다
 */
public record KrIpListStatus(boolean configured, boolean available, int ipv4Ranges, int ipv6Ranges,
        @Nullable Instant loadedAt, @Nullable Instant fileModifiedAt, @Nullable KrIpListProblem problem) {
}
