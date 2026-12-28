package dev.isaacwell.kasl.legal;

import java.util.Locale;

/**
 * 사이트가 파는 것의 종류({@code kasl.legal.sales.kinds}). 배송·반환, 제공이 시작된 뒤의 청약철회 제한(전자상거래법 제17조 ② 5호), 구매안전서비스(제24조 ③ 3호는 전송하는
 * 것을 뺀다)가 종류에 따라 갈린다.
 */
public enum SalesKind {

    /** 팔지 않는다. 설정 파일에 {@code [none]}으로 적고, 다른 값과 함께 적지 않는다. */
    NONE,

    /** 배송하는 물건. */
    GOODS,

    /** 내려받거나 온라인으로 쓰는 디지털 콘텐츠. */
    DIGITAL,

    /** 용역과 이용권(강좌, 예약, 멤버십). */
    SERVICE;

    /** 설정 파일에 적는 값. */
    public String code() {
        return name().toLowerCase(Locale.ROOT);
    }
}
