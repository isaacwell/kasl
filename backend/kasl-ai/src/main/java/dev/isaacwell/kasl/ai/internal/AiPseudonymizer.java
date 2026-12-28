package dev.isaacwell.kasl.ai.internal;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

/**
 * 가명 처리: 이름·IP 같은 값을 임시 기호({@code [[P1]]})로 바꿔 보내고 응답을 받은 뒤 서버에서 되돌린다. 대응표는 요청 하나 동안 메모리에만 있다.
 */
public final class AiPseudonymizer {

    private final Map<String, String> tokenByValue = new LinkedHashMap<>();

    /**
     * 만든다.
     *
     * @param values
     *            가릴 값. 긴 값부터 바꿔 다른 값의 일부인 값이 먼저 바뀌지 않게 한다
     */
    public AiPseudonymizer(List<String> values) {
        List<String> sorted = new ArrayList<>(new LinkedHashSet<>(values));
        sorted.sort(Comparator.comparingInt(String::length)
                .reversed());
        int number = 1;
        for (String value : sorted) {
            if (!value.isBlank()) {
                tokenByValue.put(value, "[[P" + number + "]]");
                number++;
            }
        }
    }

    /** 가릴 값이 없는지. */
    public boolean isEmpty() {
        return tokenByValue.isEmpty();
    }

    /** 값을 임시 기호로 바꾼 글. */
    public String apply(String text) {
        String result = text;
        for (Map.Entry<String, String> entry : tokenByValue.entrySet()) {
            result = result.replace(entry.getKey(), entry.getValue());
        }
        return result;
    }

    /** 임시 기호를 원래 값으로 되돌린 글. */
    public String restore(String text) {
        String result = text;
        for (Map.Entry<String, String> entry : tokenByValue.entrySet()) {
            result = result.replace(entry.getValue(), entry.getKey());
        }
        return result;
    }
}
