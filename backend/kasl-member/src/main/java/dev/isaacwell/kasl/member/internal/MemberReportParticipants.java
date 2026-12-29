package dev.isaacwell.kasl.member.internal;

import dev.isaacwell.kasl.member.MemberFeature;
import dev.isaacwell.kasl.member.MemberPrincipal;
import dev.isaacwell.kasl.moderation.ReportParticipants;
import dev.isaacwell.kasl.moderation.ReportTarget.NoticeContact;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * 신고 모듈(kasl-moderation)과 회원을 잇는다: 로그인한 신고인을 회원으로 적고, 조치를 게시자·신고인 회원의 계정 주소로 알린다. 신고 행의 회원 id는 회원 모듈의 스키마 변경이 건 외래
 * 키({@code ON DELETE SET NULL})로 회원 파기와 함께 비워진다.
 */
public class MemberReportParticipants implements ReportParticipants {

    private final MemberRepository members;

    private final MemberMails mails;

    private final MemberScheduledSuspensions suspensions;

    /**
     * @param members
     *            회원 저장소
     * @param mails
     *            회원 메일(회원이 고른 언어)
     * @param suspensions
     *            예약 정지(기관 등의 요청)
     */
    public MemberReportParticipants(MemberRepository members, MemberMails mails,
            MemberScheduledSuspensions suspensions) {
        this.members = members;
        this.mails = mails;
        this.suspensions = suspensions;
    }

    @Override
    public boolean supportsScheduledSuspension() {
        return true;
    }

    @Override
    public boolean scheduleSuspension(long memberId, Instant startsAt, Instant endsAt, String source,
            long requestId) {
        return suspensions.schedule(memberId, startsAt, endsAt, source, requestId);
    }

    @Override
    public int cancelScheduledSuspension(String source, long requestId) {
        return suspensions.cancel(source, requestId);
    }

    @Override
    public int moveScheduledSuspension(String source, long fromRequestId, long toRequestId, Set<Long> memberIds) {
        return suspensions.move(source, fromRequestId, toRequestId, memberIds);
    }

    @Override
    public @Nullable Long currentMemberId(HttpServletRequest request) {
        MemberPrincipal principal = MemberSessions.current(request);
        return principal == null ? null : principal.id();
    }

    @Override
    public Optional<NoticeContact> contact(long memberId) {
        // 상태로 거르지 않는다: 조치의 통지는 정지된 회원에게도 보내야 한다(까닭은 ReportParticipants.contact). 활성 회원만 답하는 것은 ActiveMemberLookup이다
        return members.findById(memberId)
                .map(row -> new NoticeContact(row.email(), mails.locale(row.locale())
                        .toLanguageTag()));
    }

    @Override
    public String subjectRef(long memberId) {
        return MemberFeature.subjectRef(memberId);
    }
}
