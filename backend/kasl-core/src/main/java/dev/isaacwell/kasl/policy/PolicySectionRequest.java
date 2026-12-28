package dev.isaacwell.kasl.policy;

import dev.isaacwell.kasl.core.ModuleApi;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 초안의 항목 하나를 다시 만들거나, 초안에 없는 템플릿의 항목을 넣거나, 템플릿에서 없어진 항목을 지우는 요청.
 *
 * @param heading
 *            항목의 제목 글자({@link PolicySectionsView.PolicySection#heading()}). 머리말은 빈 글자
 * @param lockVersion
 *            화면이 읽은 본문의 잠금 값. 다르면 409다
 */
@ModuleApi
public record PolicySectionRequest(@NotNull @Size(max = 500) String heading, long lockVersion) {
}
