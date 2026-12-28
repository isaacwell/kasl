/**
 * 바깥 연결: 고정 포트 목적지(SMTP, 외부 PostgreSQL)에 연결할 주소만 바꾸는 설정({@code kasl.outbound.connect-to}). 권장 인프라는 앱이 인터넷 없는 네트워크에 있고,
 * 바깥으로는 아웃바운드 프록시(HAProxy)를 거쳐서만 나간다. 이름 확인과 인증서 확인은 원래 주소로 한다.
 */
@NullMarked
package dev.isaacwell.kasl.outbound;

import org.jspecify.annotations.NullMarked;
