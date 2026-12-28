package dev.isaacwell.kasl.policy;

import dev.isaacwell.kasl.core.ModuleApi;

/**
 * 초안 작성 도우미의 답으로 초안의 본문 전체를 바꾸는 요청. 화면이 바뀌는 차이를 보이고 확인을 받은 뒤 보낸다.
 *
 * @param lockVersion
 *            화면이 읽은 본문의 잠금 값. 다르면 409다
 */
@ModuleApi
public record PolicyComposeRequest(long lockVersion) {
}
