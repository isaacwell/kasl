package dev.isaacwell.kasl.review.internal;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * 개인정보취급자 교육 화면의 응답 모양.
 */
public final class PrivacyTrainingViews {

    private PrivacyTrainingViews() {
    }

    /**
     * 교육 일정.
     *
     * @param interval
     *            정기 교육 주기
     * @param firstTraining
     *            새 관리자의 첫 교육 시기
     * @param methods
     *            교육 방법
     */
    public record PrivacyTrainingSchedule(PrivacyTrainingInterval interval, PrivacyTrainingStart firstTraining,
            List<PrivacyTrainingMethod> methods) {
    }

    /**
     * 관리자 한 사람의 교육 현황.
     *
     * @param accountId
     *            계정 id
     * @param displayName
     *            표시 이름
     * @param username
     *            로그인 이름. 표시 이름이 같은 사람을 가린다
     * @param roleName
     *            역할
     * @param handlesPersonalData
     *            역할에 개인정보를 다루는 메뉴의 권한이 있는지. 없으면 교육 대상이 아니고 {@code dueOn}과 {@code state}가 없다
     * @param lastTrainedOn
     *            마지막 교육일. 기록이 없으면 {@code null}
     * @param dueOn
     *            다음 교육의 기한. 기한이 날짜가 아니면(개인정보를 다루기 전) {@code null}
     * @param state
     *            교육 상태
     */
    public record PrivacyTrainingPerson(long accountId, String displayName, String username, String roleName,
            boolean handlesPersonalData, @Nullable LocalDate lastTrainedOn, @Nullable LocalDate dueOn,
            @Nullable PrivacyTrainingState state) {
    }

    /**
     * 화면의 첫 자료.
     *
     * @param schedule
     *            교육 일정
     * @param duty
     *            법정 의무인지
     * @param people
     *            정지되거나 만료되지 않은 관리자들. 교육이 급한 사람이 앞이고 교육 대상이 아닌 사람이 뒤다
     */
    public record PrivacyTrainingOverview(PrivacyTrainingSchedule schedule, PrivacyTrainingDuty duty,
            List<PrivacyTrainingPerson> people) {
    }

    /**
     * 교육 기록 한 건.
     *
     * @param id
     *            기록의 id
     * @param recordedAt
     *            적은 시각
     * @param trainedOn
     *            교육한 날짜(한국 시간)
     * @param attendees
     *            교육받은 관리자들의 적은 시점의 표시 이름
     * @param otherAudience
     *            관리자 계정이 없는 대상
     * @param summary
     *            내용 요약
     * @param recordedById
     *            적은 관리자의 계정 id
     * @param recordedByName
     *            적은 시점의 표시 이름
     * @param recordedByRole
     *            적은 시점의 역할
     */
    public record PrivacyTrainingRecord(long id, Instant recordedAt, LocalDate trainedOn, List<String> attendees,
            @Nullable String otherAudience, String summary, long recordedById, String recordedByName,
            String recordedByRole) {
    }
}
