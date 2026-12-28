package dev.isaacwell.kasl.sales;

/** 물건이나 유료 서비스를 파는 사이트의 테스트 설정. 테스트마다 같은 값을 써 앱을 한 번만 띄운다. */
public final class SellingSite {

    /** 파는 것: 세 종류 모두. */
    public static final String KINDS = "kasl.legal.sales.kinds=goods,digital,service";

    /** 주문할 수 있는 사람: 가입하지 않은 사람도(코어 테스트 앱에는 회원 모듈이 없다). */
    public static final String BUYERS = "kasl.legal.sales.buyers=anyone";

    /** 정기 결제: 결제한 기간까지 이용. */
    public static final String RECURRING = "kasl.legal.sales.recurring=prorated-refund";

    /** 호스팅서비스 제공자의 처음 값. */
    public static final String HOSTING = "kasl.legal.sales.hosting-provider=견본호스팅";

    private SellingSite() {
    }
}
