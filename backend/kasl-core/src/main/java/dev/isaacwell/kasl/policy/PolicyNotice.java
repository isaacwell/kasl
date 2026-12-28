package dev.isaacwell.kasl.policy;

import dev.isaacwell.kasl.core.ModuleApi;
import java.time.Period;

/**
 * 처리방침이나 이용약관을 바꿀 때 시행일 전에 알리기를 권장하는 일수.
 *
 * <p>
 * <b>법에서 온 값이 아니다</b>: 「개인정보 보호법 시행령」 제31조와 표준 개인정보 보호지침 제21조에는 예고 일수가 없고, 개인정보 처리방침 작성지침(2026.4.) 83쪽은 중대한 변경을 "개정 전
 * 또는 개정 즉시" 대조표 등으로 별도 안내하라고만 한다. 그래서 {@code ComplianceDefaults}(법에서 온 값)에 두지 않고 시행을 막지도 않는다(이용약관은 예외가 있다: 회원에게 불리한 변경은
 * {@link #TERMS_ADVERSE_CHANGE_NOTICE}보다, 판매하는 사이트의 변경은 {@link #TERMS_RECOMMENDED_CHANGE}보다 이른 시행을 막는다). 시행일이 권장보다 이르면
 * 화면이 경고하고, 그대로 시행하려면 사유를 적어야 하며 사유는 감사 로그에 남는다. 법이 요구하는 것(변경 시기와 내용의 공개, 변경 전후 비교 공개, 중대한 변경의 별도 안내)은 일수와 상관없이 지킨다.
 * 사이트가 바꾸는 설정으로 두지 않는다(권장일 뿐이라 바꿀 까닭이 적고, 고객사마다 판단하지 않게 한다).
 */
@ModuleApi
public final class PolicyNotice {

    /** 일반 변경을 알리기를 권장하는 일수. 작성지침 83쪽은 경미한 변경을 합리적 기간(예: 4주) 단위로 모아 안내할 수 있다고 한다. */
    public static final Period RECOMMENDED_CHANGE = Period.ofDays(7);

    /** 중대한 변경(처리 항목·목적 변경, 제3자 제공·국외 이전 추가)을 알리기를 권장하는 일수. */
    public static final Period RECOMMENDED_MAJOR_CHANGE = Period.ofDays(30);

    /**
     * 이용약관의 변경을 알리기를 권장하는 일수. 법정 값이 아니라 공정거래위원회의 전자상거래(인터넷사이버몰) 표준약관 제3조 ④와 온라인게임 표준약관 제4조 ⑤가 쓰는 값이다. 판매하는 사이트에는 권장이
     * 아니라 지키는 값이다: 「전자상거래 등에서의 소비자보호 지침」 Ⅲ.4.가가 적용일 7일 전(소비자에게 불리하면 30일 전)부터 개정 전후를 비교해 공지하라고 하므로 이보다 이른 시행을 막는다.
     */
    public static final Period TERMS_RECOMMENDED_CHANGE = Period.ofDays(7);

    /**
     * 회원에게 불리한 이용약관의 변경을 시행일 전에 알리는 일수. 같은 표준약관들의 값이다(온라인게임 표준약관은 중대한 사항의 변경도 30일). 권장이 아니라 지키는 값이다: 이용약관 초안 제3조 ③이 약속한
     * 기간이라 이보다 이른 시행을 예외 없이 막는다.
     */
    public static final Period TERMS_ADVERSE_CHANGE_NOTICE = Period.ofDays(30);

    private PolicyNotice() {
    }
}
