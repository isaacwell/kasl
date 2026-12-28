package dev.isaacwell.kasl.repotools.taskqueue;

import java.util.Set;

/**
 * 도는 작업의 프로세스를 다루는 핸들({@code check all}에서는 {@code checkall.StageIo}가 구현한다). {@link QueueRunner}가 중단 신호를 받았을 때 쓴다.
 */
public interface TaskHandle {

    /**
     * 중단: 돌고 있는 명령과 하위 프로세스에 TERM을 보낸다. 다음 명령은 띄우지 않는다.
     *
     * @param sendSignal
     *            TERM을 보내는가. 아니면(같은 신호를 이미 받았다) 기다리기만 한다
     */
    void terminate(boolean sendSignal);

    /** 아는 프로세스(돌고 있는 명령과 그 하위)가 하나라도 살아 있는가. */
    boolean processesAlive();

    /** 아는 프로세스를 모두 KILL한다. */
    void kill();

    /** 돌고 있는 명령과 그 하위 프로세스의 pid(자원 기록이 컨테이너를 작업에 맞출 때). */
    Set<Long> processIds();
}
