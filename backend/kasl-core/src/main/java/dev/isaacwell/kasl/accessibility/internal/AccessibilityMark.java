package dev.isaacwell.kasl.accessibility.internal;

import dev.isaacwell.kasl.files.ImageDescriptionView;
import java.time.Instant;
import java.time.LocalDate;
import org.jspecify.annotations.Nullable;

/**
 * 최고관리자가 적은 인증마크 정보. 관리자 화면이 보는 모양이다.
 *
 * @param certifier
 *            인증기관
 * @param certifiedOn
 *            인증일(한국 날짜)
 * @param expiresOn
 *            만료일(한국 날짜, 이날까지 보인다)
 * @param scope
 *            인증 범위
 * @param image
 *            올린 마크 이미지. 파일이 지워졌으면 {@code null}
 * @param altText
 *            공개 화면의 대체 텍스트(한국어). 인증기관과 만료일로 만든다
 * @param status
 *            지금 상태
 * @param daysLeft
 *            만료일까지 남은 날(오늘이 만료일이면 0, 지났으면 음수)
 * @param updatedByName
 *            마지막으로 적은 관리자
 * @param updatedAt
 *            마지막으로 적은 시각
 * @param version
 *            버전(고칠 때 함께 보낸다)
 */
public record AccessibilityMark(String certifier, LocalDate certifiedOn, LocalDate expiresOn, String scope,
        @Nullable ImageDescriptionView image, String altText, AccessibilityMarkStatus status, long daysLeft,
        String updatedByName, Instant updatedAt, long version) {
}
