package dev.isaacwell.kasl.member.internal;

import dev.isaacwell.kasl.member.MemberContact;
import dev.isaacwell.kasl.member.MemberLookup;
import java.time.Instant;
import java.util.Collection;
import java.util.Map;
import java.util.Optional;

/**
 * 사이트의 기능에 활성 회원의 주소와 가입 시각, 탈퇴하지 않은 회원의 지금 닉네임을 알려 준다.
 */
public class ActiveMemberLookup implements MemberLookup {

    private final MemberRepository members;

    private final MemberMails mails;

    /**
     * @param members
     *            회원 저장소
     * @param mails
     *            회원 메일(회원이 고른 언어)
     */
    public ActiveMemberLookup(MemberRepository members, MemberMails mails) {
        this.members = members;
        this.mails = mails;
    }

    @Override
    public Optional<MemberContact> contact(long memberId) {
        return active(memberId).map(row -> new MemberContact(row.email(), mails.locale(row.locale())));
    }

    @Override
    public Optional<Instant> joinedAt(long memberId) {
        return active(memberId).map(MemberRow::createdAt);
    }

    @Override
    public Map<Long, String> nicknames(Collection<Long> memberIds) {
        return members.nicknames(memberIds);
    }

    private Optional<MemberRow> active(long memberId) {
        return members.findById(memberId)
                .filter(row -> row.status() == MemberStatus.ACTIVE);
    }
}
