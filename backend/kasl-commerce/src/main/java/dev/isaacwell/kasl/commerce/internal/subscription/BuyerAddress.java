package dev.isaacwell.kasl.commerce.internal.subscription;

import java.util.Locale;

/**
 * 구매자에게 알릴 전자우편주소와 언어.
 */
record BuyerAddress(String email, Locale locale) {

    /** 로그에 전자우편주소가 남지 않게 한다. */
    @Override
    public String toString() {
        return "BuyerAddress[" + locale.toLanguageTag() + "]";
    }
}
