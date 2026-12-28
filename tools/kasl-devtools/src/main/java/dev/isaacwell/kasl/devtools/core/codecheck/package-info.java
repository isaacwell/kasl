/**
 * 정적 분석 검사(check code)와 비밀 값 유출 검사(check leaks)가 함께 쓰는 부품: 검사 도구의 고정 버전(kasl/check-images.env), 도구를 고정 버전으로 띄우는 방법(이
 * PC의 같은 버전, 고정 이미지 컨테이너, uvx, 공식 릴리스), 지금 트리의 복사본, semgrep 결과의 판정(예외 주석과 경로 예외). KASL 저장소의 검사와 사이트의 검사가 같은 코드를 쓴다.
 */
@NullMarked
package dev.isaacwell.kasl.devtools.core.codecheck;

import org.jspecify.annotations.NullMarked;
