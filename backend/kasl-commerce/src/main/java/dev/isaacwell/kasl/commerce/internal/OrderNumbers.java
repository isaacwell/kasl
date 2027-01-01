package dev.isaacwell.kasl.commerce.internal;

import java.security.SecureRandom;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.random.RandomGenerator;

/**
 * 주문 번호와 결제의 참조 번호. 추측할 수 없게 무작위로 만든다.
 */
public class OrderNumbers {

    /** 구분하기 어려운 글자(0과 O, 1과 I와 L)를 제외한 숫자와 대문자. */
    private static final String READABLE = "23456789ABCDEFGHJKMNPQRSTUVWXYZ";

    private static final String REFERENCE = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ";

    private static final int ORDER_RANDOM_LENGTH = 10;

    private static final int REFERENCE_LENGTH = 24;

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyMMdd")
            .withZone(CommerceFeature.ZONE);

    private final RandomGenerator random;

    /** 안전한 난수를 사용한다. */
    public OrderNumbers() {
        this(new SecureRandom());
    }

    /**
     * @param random
     *            난수. 테스트가 같은 번호가 나오는 경우를 만든다
     */
    OrderNumbers(RandomGenerator random) {
        this.random = random;
    }

    /** 주문 번호: 주문한 날 여섯 자리와 무작위 열 자. */
    public String order(Instant now) {
        return DATE.format(now) + "-" + pick(READABLE, ORDER_RANDOM_LENGTH);
    }

    /** 결제 시도와 결제 수단 등록의 참조 번호: 대문자와 숫자 스물네 자. */
    public String reference() {
        return pick(REFERENCE, REFERENCE_LENGTH);
    }

    private String pick(String alphabet, int length) {
        StringBuilder text = new StringBuilder(length);
        for (int index = 0; index < length; index++) {
            text.append(alphabet.charAt(random.nextInt(alphabet.length())));
        }
        return text.toString();
    }
}
