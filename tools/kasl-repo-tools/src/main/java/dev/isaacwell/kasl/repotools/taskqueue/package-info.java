/**
 * 작업 대기열: 정한 예산 안에서 작업을 고정 순서로 시작하는 계산({@link dev.isaacwell.kasl.repotools.taskqueue.Scheduler})과 작업 프로세스를 띄우고 중단 신호를
 * 처리하는 실행기({@link dev.isaacwell.kasl.repotools.taskqueue.QueueRunner}). {@code check all}과 {@code ./kasl-repo test ui}가
 * 함께 쓴다.
 */
@NullMarked
package dev.isaacwell.kasl.repotools.taskqueue;

import org.jspecify.annotations.NullMarked;
