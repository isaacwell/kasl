/**
 * 사이트의 이미지, 릴리스, 정적 분석: {@code release build|scan|verify|load}, {@code build image}, {@code check image},
 * {@code check leaks}, {@code check code}, {@code sbom find|scan}.
 *
 * <p>
 * {@code core}와 JDK에만 기대고, 앱 이미지의 Containerfile, squawk 설정, semgrep 규칙, trivy 이미지를 이 패키지의 리소스로 갖는다. 배포 템플릿
 * ({@code deploy/})은 읽지 않는다. 릴리스에 이미지를 더하는 것(권장 인프라의 pgaudit DB 이미지)은 확장점
 * {@link dev.isaacwell.kasl.devtools.release.ReleaseExtension}으로 붙는다.
 */
@NullMarked
package dev.isaacwell.kasl.devtools.release;

import org.jspecify.annotations.NullMarked;
