package dev.isaacwell.kasl.replay;

import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * 다시 적용 기록 한 줄 ({@code docs/recipes/README.md} "다시 적용 기록").
 *
 * @param at
 *            파일에 쓴 시각(커밋 직전)
 * @param writer
 *            쓴 앱 인스턴스의 표시(인스턴스 id와 시작 시각). 파일도 이 값마다 따로다
 * @param seq
 *            그 인스턴스가 쓴 순번(1부터)
 * @param kind
 *            종류. 처리기({@link ReplayHandler#kind()})를 고르는 값
 * @param target
 *            대상
 * @param tx
 *            같은 트랜잭션에서 쓴 줄을 묶는 표시
 * @param payload
 *            다시 적용에 필요한 값
 */
public record ReplayRecord(Instant at, String writer, long seq, String kind, ReplayTarget target, String tx,
        Map<String, @Nullable Object> payload) {

    /**
     * 값을 고칠 수 없게 복사한다.
     */
    public ReplayRecord {
        payload = Collections.unmodifiableMap(new LinkedHashMap<>(payload));
    }

    /**
     * 기록 하나를 가리키는 표시({@code <writer>#<seq>}). {@code replay --exclude=…}에 쓴다.
     */
    public String id() {
        return writer + "#" + seq;
    }
}
