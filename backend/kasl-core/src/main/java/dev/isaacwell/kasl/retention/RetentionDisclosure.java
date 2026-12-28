package dev.isaacwell.kasl.retention;

import java.util.Locale;

/**
 * 법령상 보존 의무(형사소송법 제215조의2의 보전요청)로 건 보류를 본인에게 드러낼지. 법이 정하지 않은 자리라 KASL이 정하지 않고 운영자가 등록할 때 고른다(기본값이 없다).
 *
 * <p>
 * 제215조의2 ⑧은 보전요청 사실을 "외부에 공개·누설"하지 못하게 한다. 본인이 그 "외부"인지는 정해지지 않았다. 대법원은 비슷한 통신비밀보호법 제11조 ②를 정보주체에게도 적용했다(2010다79206,
 * 2011다76617). ⑧에는 기한이 없다.
 */
public enum RetentionDisclosure {

    /** 숨김(보전 중만): 보류가 살아 있는 동안 본인에게 알리지 않는다. */
    HIDE_WHILE_HELD,

    /** 숨김(해제 뒤에도): 해제 뒤에도 알리지 않는다(⑧에 기한이 없다고 본다). */
    HIDE_AFTER_RELEASE,

    /** 본인에게 알림: 수사기관이 통지해도 된다고 확인하면 화면의 "본인에게 통지 보내기"를 쓸 수 있다. */
    NOTIFY;

    /**
     * 보류가 살아 있는 동안 비밀로 하는지. {@link #NOTIFY}만 아니다.
     */
    public boolean secret() {
        return this != NOTIFY;
    }

    /**
     * 표시 이름의 메시지 키.
     */
    public String labelKey() {
        return "kasl.retention.disclosure." + name().toLowerCase(Locale.ROOT)
                .replace('_', '-');
    }
}
