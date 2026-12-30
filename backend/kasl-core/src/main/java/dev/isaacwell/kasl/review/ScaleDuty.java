package dev.isaacwell.kasl.review;

import dev.isaacwell.kasl.core.ModuleApi;

/**
 * 규모에 따른 의무 가운데 이행했는지를 이 사이트에 적는 것. 운영 주체의 법적 성격 질문 5·6의 답이 대상일 때만 묻는다.
 */
@ModuleApi
public enum ScaleDuty {

    /** 손해배상책임 보장(개인정보 보호법 제39조의7): 보험·공제 가입이나 준비금 적립. 해마다 다시 확인한다. */
    DAMAGE_GUARANTEE("damage-guarantee"),

    /** 정보보호 최고책임자의 지정·신고(정보통신망법 제45조의3). 한 번 하면 되는 의무다. */
    CISO("ciso");

    private final String key;

    ScaleDuty(String key) {
        this.key = key;
    }

    /** 메시지 키에 쓰는 이름. */
    public String key() {
        return key;
    }
}
