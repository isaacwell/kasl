package dev.isaacwell.kasl.policy.internal;

import jakarta.validation.constraints.NotNull;
import org.jspecify.annotations.Nullable;

/**
 * 처리방침에 적는 사이트의 값을 바꾸는 요청. 빈 칸은 저장한 값을 지운다(처리자 이름은 설정 파일의 처음 값으로 돌아간다). 길이와 글자는 {@link PolicyContacts}가 검사한다.
 *
 * @param processorName
 *            개인정보처리자의 이름
 * @param officerName
 *            보호책임자의 성명
 * @param officerTitle
 *            보호책임자의 직위
 * @param officerPhone
 *            보호책임자의 전화번호
 * @param officerEmail
 *            보호책임자의 이메일
 * @param officerDepartment
 *            개인정보 보호 담당부서(고충 처리)
 * @param accessDepartment
 *            열람 청구 접수 부서
 * @param accessContact
 *            그 부서의 연락처
 * @param version
 *            화면이 읽은 값의 표시({@link PolicyContactsView#version()})
 * @param nameChange
 *            처리자 이름을 바꿀 때 그 까닭: {@code rename}(상호만 바뀜) 또는 {@code transfer}(영업양도·합병 등으로 처리자가 바뀜, 「개인정보 보호법」 제27조). 이름이
 *            바뀌면 꼭 있어야 하고 감사 로그에 남는다
 * @param noDepartment
 *            담당부서가 따로 없는지. 참이면 담당부서 칸의 값은 보지 않고 비운다. 열람 청구 접수 부서와는 상관없다. 없으면 거짓
 * @param accessByOfficer
 *            열람 청구를 보호책임자(담당부서)의 연락처로 함께 받는지. 참이면 접수 부서와 그 연락처의 값은 보지 않고 비운다. 거짓이면 접수 부서의 이름이 꼭 있어야 한다. 없으면 보낸 부서 이름이
 *            비었는지로 정한다. 따로 저장하지 않는다: 저장한 부서 이름이 비어 있으면 함께 받는 것이다({@link PolicyContactsView#accessByOfficer()})
 */
public record PolicyContactsUpdateRequest(@Nullable String processorName, @Nullable String officerName,
        @Nullable String officerTitle, @Nullable String officerPhone, @Nullable String officerEmail,
        @Nullable String officerDepartment, @Nullable String accessDepartment, @Nullable String accessContact,
        @NotNull String version, @Nullable String nameChange,
        @Nullable Boolean noDepartment, @Nullable Boolean accessByOfficer) {
}
