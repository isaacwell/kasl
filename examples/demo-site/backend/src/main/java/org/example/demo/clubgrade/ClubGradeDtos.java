package org.example.demo.clubgrade;

import dev.isaacwell.kasl.audit.PersonalDataView;
import dev.isaacwell.kasl.member.MemberFeature;
import jakarta.validation.constraints.PositiveOrZero;
import org.jspecify.annotations.Nullable;

/**
 * 동호회 등급 관리자 API의 요청과 응답.
 */
public final class ClubGradeDtos {

    private ClubGradeDtos() {
    }

    /**
     * 회원 한 명의 등급. 회원의 정보라 {@link PersonalDataView}다: 이 응답을 내보낼 때 코어가 열람 기록을 남긴다.
     *
     * @param memberId
     *            회원 번호
     * @param grade
     *            등급. 정하지 않았으면 null
     * @param version
     *            동시 수정을 막는 값. 정한 적이 없으면 0
     */
    public record ClubGradeView(long memberId, @Nullable ClubGrade grade, long version) implements PersonalDataView {

        @Override
        public String subjectRef() {
            return MemberFeature.subjectRef(memberId);
        }
    }

    /**
     * 등급을 정한다.
     *
     * @param grade
     *            새 등급. null이면 정하지 않은 상태로 되돌린다
     * @param version
     *            화면이 읽은 {@link ClubGradeView#version()}
     */
    public record ClubGradeRequest(@Nullable ClubGrade grade, @PositiveOrZero long version) {
    }
}
