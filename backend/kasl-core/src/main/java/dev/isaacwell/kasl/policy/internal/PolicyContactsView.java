package dev.isaacwell.kasl.policy.internal;

import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * 처리방침에 적는 사이트의 값 ({@link PolicyContacts}). 빈 칸은 빈 글자다.
 *
 * @param organizationType
 *            운영 주체의 종류({@code nonprofit}·{@code commercial}·{@code public}). 화면이 처리자 이름 칸의 이름을 고른다(commercial은 상호, 그 밖은
 *            법인·단체 이름)
 * @param processorName
 *            지금 적용되는 처리자 이름. 관리자가 저장한 값이 없으면 설정 파일의 값이고, 둘 다 없으면 {@code null}
 * @param processorNameStored
 *            관리자가 저장한 이름인지(아니면 설정 파일의 처음 값이다)
 * @param configuredProcessorName
 *            설정 파일의 처음 값({@code kasl.legal.processor-name}). 없으면 {@code null}
 * @param processorNameInEffect
 *            시행하거나 시행을 예약한 문서가 하나라도 있는지(사이트가 문서로 운영을 시작했는지). 그때만 이름을 바꾼 까닭을 묻는다(처음 정할 때는 묻지 않는다)
 * @param officerName
 *            개인정보 보호책임자의 성명
 * @param officerTitle
 *            보호책임자의 직위
 * @param officerPhone
 *            보호책임자의 전화번호
 * @param officerEmail
 *            보호책임자의 이메일
 * @param officerDepartment
 *            개인정보 보호 담당부서(고충 처리)
 * @param accessDepartment
 *            열람 청구를 접수·처리하는 부서. 비었으면 보호책임자(담당부서)의 연락처로 함께 받는다({@link #accessByOfficer()})
 * @param accessContact
 *            그 부서의 연락처
 * @param noDepartment
 *            담당부서가 따로 없다고 골랐는지. 참이면 담당부서 칸은 비어 있고 처리방침의 보호책임자 항목에는 보호책임자만 적힌다. 열람 청구 접수 부서와는 상관없다
 * @param missingRequired
 *            처리방침에 꼭 적어야 하는데 빈 값({@link PolicyContacts#missingRequired()}). 비었으면 법정 최소를 채운 것이다
 * @param missingRecommended
 *            작성지침이 권장하는데 빈 값({@link PolicyContacts#missingRecommended()})
 * @param version
 *            읽은 값의 표시. 바꿀 때 그대로 돌려준다(다른 사람이 먼저 바꿨으면 409)
 */
public record PolicyContactsView(String organizationType, @Nullable String processorName, boolean processorNameStored,
        @Nullable String configuredProcessorName, boolean processorNameInEffect, String officerName,
        String officerTitle, String officerPhone,
        String officerEmail, String officerDepartment, String accessDepartment, String accessContact,
        boolean noDepartment, List<String> missingRequired, List<String> missingRecommended, String version) {

    /** 목록을 고칠 수 없게 복사한다. */
    public PolicyContactsView {
        missingRequired = List.copyOf(missingRequired);
        missingRecommended = List.copyOf(missingRecommended);
    }

    /**
     * 열람 청구를 보호책임자(담당부서)의 연락처로 함께 받는지: 접수 부서를 적지 않은 것이 그 뜻이다. 처리방침 초안(적은 값만 받는다)과 연락처 화면의 체크박스가 같은 뜻으로 읽는다.
     */
    boolean accessByOfficer() {
        return accessDepartment.isBlank();
    }
}
