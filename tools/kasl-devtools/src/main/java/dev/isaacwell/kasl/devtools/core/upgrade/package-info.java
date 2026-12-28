/**
 * 업그레이드 안내: 버전마다의 안내 파일({@code kasl/upgrade/<버전>.txt})을
 * 읽고({@link dev.isaacwell.kasl.devtools.core.upgrade.UpgradeNotes}), 사이트에 검사를
 * 돌린다({@link dev.isaacwell.kasl.devtools.core.upgrade.UpgradeChecks}). {@code upgrade} 명령과 릴리스 빌드의 거부
 * ({@link dev.isaacwell.kasl.devtools.core.upgrade.UpgradeGate})가 같은 코드를 쓴다. site·release 어느 쪽에서도 부를 수 있게 core에 둔다.
 */
@NullMarked
package dev.isaacwell.kasl.devtools.core.upgrade;

import org.jspecify.annotations.NullMarked;
