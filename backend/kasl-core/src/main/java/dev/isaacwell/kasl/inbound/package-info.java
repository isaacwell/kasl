/**
 * 외부 서버가 보내는 인증된 POST(통지, 웹훅)를 받는 주소. 사이트와 선택 모듈은 {@link dev.isaacwell.kasl.inbound.InboundCall}로 주소를 선언하고
 * {@link dev.isaacwell.kasl.inbound.InboundVerifier}로 보낸 쪽을 확인한다. 크기와 횟수의 제한, 재전송과 중복의 확인, 트랜잭션은 코어가 맡는다.
 */
@NullMarked
package dev.isaacwell.kasl.inbound;

import org.jspecify.annotations.NullMarked;
