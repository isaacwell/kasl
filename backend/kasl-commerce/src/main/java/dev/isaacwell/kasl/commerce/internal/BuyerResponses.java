package dev.isaacwell.kasl.commerce.internal;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;

/**
 * 구매자 API의 응답. 주문은 구매자 한 사람의 정보이므로 저장하지 않게 한다.
 */
final class BuyerResponses {

    private BuyerResponses() {
    }

    static <T> ResponseEntity<T> noStore(T body) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore()
                        .cachePrivate())
                .body(body);
    }
}
