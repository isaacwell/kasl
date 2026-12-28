package dev.isaacwell.kasl.legal;

import java.util.Locale;

/**
 * 주문할 수 있는 사람({@code kasl.legal.sales.buyers}).
 */
public enum SalesBuyers {

    /** 회원만 주문한다. 회원 모듈이 있어야 한다. */
    MEMBERS,

    /** 가입하지 않은 사람도 주문한다. */
    ANYONE;

    /** 설정 파일에 적는 값. */
    public String code() {
        return name().toLowerCase(Locale.ROOT);
    }
}
