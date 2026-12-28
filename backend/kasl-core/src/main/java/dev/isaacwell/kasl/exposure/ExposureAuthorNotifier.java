package dev.isaacwell.kasl.exposure;

import dev.isaacwell.kasl.core.ModuleApi;
import java.time.Instant;

/**
 * 관리자가 노출 점검 화면에서 회원의 글을 지웠다고 쓴 회원에게 알린다. 회원 모듈이 이메일로 구현한다. 빈이 없으면 알리지 않는다.
 *
 * <p>
 * {@link ExposureDeletion.OnFindings}로 지운 글에만 부른다. 관리 화면이 있는 글({@link ExposureDeletion#onScreen})은 그 화면의 삭제가 알린다.
 */
@ModuleApi
public interface ExposureAuthorNotifier {

    /**
     * 지웠다고 알린다. 지운 트랜잭션 안에서, 글이 정말 없어진 것을 확인한 뒤에 부른다. 예외를 던지면 삭제도 되돌아간다.
     *
     * <p>
     * 글의 내용과 관리자가 적은 사유는 주지 않는다: 다른 사람의 개인정보가 들어 있을 수 있다.
     *
     * @param memberId
     *            글을 쓴 회원의 id
     * @param kindNameKey
     *            글의 종류 이름의 메시지 키({@link ExposureSource#nameKey}). 받는 사람의 언어로 풀어 쓴다
     * @param writtenAt
     *            글을 쓴 때
     */
    void deleted(long memberId, String kindNameKey, Instant writtenAt);
}
