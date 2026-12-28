/**
 * 실행 jar의 버전·릴리스 정보와 오픈소스 목록(SBOM)·고지 파일 읽기, 버전 정보 관리자 API, 서버 명령 {@code sbom}의 내부 구현. 사이트 Gradle 플러그인과 Vite 플러그인이 빌드 때
 * jar에 넣은 것을 읽기만 한다. 사이트 코드는 쓰지 않는다.
 */
@NullMarked
package dev.isaacwell.kasl.release.internal;

import org.jspecify.annotations.NullMarked;
