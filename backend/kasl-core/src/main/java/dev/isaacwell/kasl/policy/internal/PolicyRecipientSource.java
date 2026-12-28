package dev.isaacwell.kasl.policy.internal;

import dev.isaacwell.kasl.policy.PolicyRecipient;
import java.util.List;

/**
 * 처리방침 초안에 적을 제공받는 자를 내놓는 자리. 코어의 제공받는 자 목록이 등록한다. 처리방침 기능은 이 값을 초안 템플릿에만 넘긴다.
 */
@FunctionalInterface
public interface PolicyRecipientSource {

    /** 쓰는 중인 제공받는 자. */
    List<PolicyRecipient> recipients();
}
