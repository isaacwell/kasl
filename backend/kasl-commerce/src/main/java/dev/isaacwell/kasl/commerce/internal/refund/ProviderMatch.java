package dev.isaacwell.kasl.commerce.internal.refund;

/** 업체의 관리 화면에서 한 환급을 어느 실패한 환급에서 제외했는지({@code commerce_refund.provider_match}). */
enum ProviderMatch {

    /** 실패한 환급이 하나뿐이어서 그 환급에서 제외했다. */
    SINGLE,

    /** 실패한 환급이 여럿이어서 기한이 빠른 것부터 제외했다. 업체는 어느 환급이었는지 알려 주지 않으므로 추정이다. */
    ORDERED,

    /** 관리자가 실패한 환급과 같은 환급으로 확인했다. */
    CONFIRMED,

    /** 제외할 환급이 없었다. 다음에 요청하는 환급과 같은 것일 수 있어 관리자가 확인하기 전에는 그 환급을 요청하지 않는다. */
    UNMATCHED
}
