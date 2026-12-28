package dev.isaacwell.kasl.retention;

import java.util.Locale;

/**
 * 동의 항목을 보관하는 중에 본인이 동의를 철회하면 개인정보 보호법 제37조 ④의 사유(지체 없이 파기하지 않는 까닭)를 알릴지. 법이 정하지 않은 자리라 운영자가 보전요청 보류를 등록할 때 고른다(기본값이
 * 없다). 어느 쪽이든 화면이 본인에게 자동으로 보내지는 않는다.
 */
public enum RetentionConsentNotice {

    /** 알리지 않음: 제6조(다른 법률의 특별한 규정)와 형사소송법 제215조의2 ⑧이 앞선다고 본다. */
    NONE,

    /** 일반 문구로 알림: 보전요청을 드러내지 않는 일반 문구("법령에 따라 보존해야 하는 정보")로 알린다. */
    GENERIC;

    /**
     * 표시 이름의 메시지 키.
     */
    public String labelKey() {
        return "kasl.retention.consent-notice." + name().toLowerCase(Locale.ROOT);
    }
}
