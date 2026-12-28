package dev.isaacwell.kasl.legal;

/**
 * 회원이라는 사실만으로 민감정보(개인정보 보호법 제23조 ①: 사상·신념, 노동조합·정당의 가입·탈퇴, 정치적 견해, 건강, 성생활 등)가 드러나는지 (질문 3). 판단이 어려우면 "예"를 고른다.
 */
public enum SensitiveMembership {

    /** 드러난다(종교 단체, 노동조합, 정당·정치단체, 환우회, 장애인 단체, 성소수자 단체 등). */
    YES,

    /** 드러나지 않는다(도서관·문화센터, 학원, 동창회, 일반 협회·동호회, 쇼핑몰, 기업 홍보 사이트 등). */
    NO;

    /** 민감정보로 다루는지. */
    public boolean sensitive() {
        return this == YES;
    }
}
