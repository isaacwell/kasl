package dev.isaacwell.kasl.policy.internal;

import java.util.List;
import java.util.Set;

/**
 * 처리방침 "처리 목적·항목" 표의 한 행과, 그 행의 정보가 누구의 것인지.
 *
 * <p>
 * 국외 이전 항목은 행마다의 {@link Subject}로 정보별 근거를 적는다. 행을 만들 때 반드시 정하게 해, 행을 더하고 국외 이전의 근거를 빠뜨리는 일이 없게 한다.
 *
 * @param subjects
 *            그 행의 정보를 낸 사람들. 하나 이상이다
 * @param cells
 *            법적 근거, 목적, 항목, 보유 기간
 */
record ProcessingRow(Set<Subject> subjects, List<String> cells) {

    /** 정보의 주인. 국외 이전 항목에 이 차례로 적는다. 더하면 {@code PolicyTemplates}가 그 사람의 근거 줄을 적기 전에는 컴파일되지 않는다. */
    enum Subject {
        /** 회원과 가입을 신청한 사람 */
        MEMBER,
        /** 댓글을 쓴 비회원 */
        GUEST_COMMENTER,
        /** 게시물이나 댓글을 신고한 사람 */
        REPORTER,
        /** 저작권 게시 중단·재개를 요청한 사람과 후보자 */
        REQUESTER,
        /** 주문한 사람 */
        BUYER,
        /** 개인정보의 열람 등을 요구한 사람 */
        PRIVACY_REQUESTER,
        /** 접속 정보가 남는 방문자 */
        VISITOR,
        /** 공개 양식을 낸 사람 */
        FORM_SUBMITTER,
        /** 사이트 기능을 이용하면서 자기 정보를 낸 사람({@code ProcessingSubjects.SITE_USERS}로 선언한 처리) */
        FEATURE_USER,
        /** 가입을 초대받았지만 아직 가입하지 않은 사람 */
        INVITEE,
        /** 구매자가 적은, 상품을 받는 사람 */
        RECIPIENT,
        /** 기관이 보낸 서류에 적힌 사람 */
        AGENCY_DOCUMENT,
        /** 사이트 기능이 처리하지만 자기 정보를 직접 내지 않은 사람({@code ProcessingSubjects.OTHER_PEOPLE}로 선언한 처리) */
        FEATURE_OTHER_PERSON,
        /** 관리자가 도우미에서 직접 적은 처리(종이 신청서 등)의 정보주체. 사이트에 저장하는지 알 수 없어 근거를 적지 않는다 */
        WRITTEN_BY_ADMIN
    }

    ProcessingRow {
        if (subjects.isEmpty()) {
            throw new IllegalArgumentException("처리하는 정보가 누구의 것인지 정해야 합니다.");
        }
    }

    static ProcessingRow of(Subject subject, String basis, String purpose, String items, String retention) {
        return new ProcessingRow(Set.of(subject), List.of(basis, purpose, items, retention));
    }
}
