/**
 * 사이트용 API 목록({@code ./kasl-repo check public-api}, {@code update public-api}). 사이트 코드가 쓸 수 있는 Java 타입과 멤버, 프론트 패키지의
 * export, {@code kasl.*} 설정 이름을 생성 파일로 커밋하고, {@code release freeze}가 고정한 직전 릴리스의 목록과 비교해 깨지는 변경이 업그레이드 안내에 적혔는지 본다.
 */
@NullMarked
package dev.isaacwell.kasl.repotools.checkpublicapi;

import org.jspecify.annotations.NullMarked;
