/**
 * 권장 인프라(Podman Quadlet, Caddy, Cloudflare, pgaudit DB 이미지, 서버 도구 번들)의 운영자 PC 명령과 릴리스 확장. 사이트가
 * {@code kaslInfra=recommended}일 때만 받는다. kasl-devtools의 {@code core}와 {@code release}(확장점)에만 의존하고, 프레임워크는 이 패키지에 의존하지
 * 않는다(kasl-repo-tools의 {@code InfraBoundaryTest}가 지킨다).
 */
@NullMarked
package dev.isaacwell.kasl.infra;

import org.jspecify.annotations.NullMarked;
