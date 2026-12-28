package dev.isaacwell.kasl.member.internal;

import dev.isaacwell.kasl.exposure.ExposureAuthorNotifier;
import java.time.Instant;

/**
 * 관리자가 노출 점검 화면에서 지운 글을 쓴 회원에게 이메일로 알린다.
 */
public final class MemberExposureNotices implements ExposureAuthorNotifier {

    private final MemberRepository members;

    private final MemberMails mails;

    /**
     * @param members
     *            회원 표
     * @param mails
     *            회원 메일
     */
    public MemberExposureNotices(MemberRepository members, MemberMails mails) {
        this.members = members;
        this.mails = mails;
    }

    @Override
    public void deleted(long memberId, String kindNameKey, Instant writtenAt) {
        // 글의 작성자는 회원 행을 가리키므로 늘 있다. 외래 키가 없는 기능이 탈퇴한 회원을 주면 보낼 곳이 없다
        members.findById(memberId)
                .ifPresent(member -> mails.exposureDeleted(member.email(), member.locale(), kindNameKey, writtenAt));
    }
}
