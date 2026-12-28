package dev.isaacwell.kasl.member.archfixture;

import dev.isaacwell.kasl.member.MemberBodyRequest;

/** 회원의 편집기가 보낸 HTML을 정화하지 않고 꺼내는 잘못된 사이트 코드. */
public class ReadsRawMemberBody {

    public String read(MemberBodyRequest request) {
        return request.html();
    }
}
