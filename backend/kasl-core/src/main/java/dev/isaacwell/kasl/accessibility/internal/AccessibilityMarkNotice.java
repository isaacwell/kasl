package dev.isaacwell.kasl.accessibility.internal;

import dev.isaacwell.kasl.files.PublicImage;
import java.time.LocalDate;

/**
 * 공개 화면에 보이는 인증마크. 유효기간(인증일부터 만료일까지, 한국 날짜) 안에만 나온다.
 *
 * <p>
 * 인증기관과 유효기간은 그림 안에만 두지 않고 글로도 낸다(시행령 별표 3의 3: 인증기관과 유효기간을 명확히 표시): 화면이 대체 텍스트와 마크 옆의 글을 이 값으로 만든다.
 *
 * @param certifier
 *            인증기관
 * @param certifiedOn
 *            인증일
 * @param expiresOn
 *            만료일
 * @param scope
 *            인증 범위(시행령 제23조 ②: 홍보할 때 범위와 유효기간을 함께 밝힌다)
 * @param image
 *            마크 이미지
 */
public record AccessibilityMarkNotice(String certifier, LocalDate certifiedOn, LocalDate expiresOn, String scope,
        PublicImage image) {
}
