package dev.isaacwell.kasl.devtools.core;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiConsumer;

import org.jspecify.annotations.Nullable;

/**
 * 중단 신호(INT, TERM, HUP). bash의 {@code trap '…' INT TERM HUP}에 해당한다.
 *
 * <p>
 * 첫 신호를 받으면 그 이름을 적어 두고 {@code System.exit(128 + 신호 번호)}로 끝낸다. 종료 훅이 {@link Cleanups#runAll()}을 돌린다(돌고 있는 프로세스를 하위까지
 * TERM으로 끄고, 등록한 정리를 돈다). 정리 중에 신호를 한 번 더 받으면 돌고 있는 프로세스를 모두 KILL하고 바로 끝낸다.
 *
 * <p>
 * JDK의 신호 API({@code sun.misc.Signal}, 모듈 {@code jdk.unsupported})를 리플렉션으로 쓴다: 컴파일 경고(-Werror) 없이 쓰기 위해서다. 쓸 수 없는 JDK면
 * JVM의 기본 동작(종료 훅만, 종료 코드는 같다)으로 돈다. Windows에는 HUP이 없다.
 *
 * <p>
 * 끝내기 전에 할 일이 긴 명령(하위 프로세스마다 정리를 기다린 뒤 요약을 찍는 {@code check all})은 {@link #intercept}로 신호를 직접 받는다. 거는 동안에는 위의 동작 대신 처리기만
 * 부른다(두 번째 신호도).
 */
public final class Signals {

    private static final AtomicInteger COUNT = new AtomicInteger();
    private static volatile @Nullable String received;
    private static final AtomicReference<@Nullable BiConsumer<String, Integer>> INTERCEPTOR = new AtomicReference<>();

    private Signals() {
    }

    /** 신호 처리를 건다. 디스패처가 시작할 때 한 번 부른다. */
    public static void install() {
        List<String> names = Os.isWindows() ? List.of("INT", "TERM") : List.of("INT", "TERM", "HUP");
        for (String name : names) {
            try {
                handle(name);
            } catch (ReflectiveOperationException | RuntimeException e) {
                // 이 JDK에서는 쓸 수 없다. 종료 훅만으로 정리한다
            }
        }
    }

    /** 받은 첫 신호의 이름(INT, TERM, HUP). 받지 않았으면 비어 있다. 정리에서 "중단 (TERM 신호)"를 찍을 때 쓴다. */
    public static Optional<String> received() {
        return Optional.ofNullable(received);
    }

    /**
     * 신호를 명령이 직접 다룬다. 거는 동안 받는 신호(첫 번째도 두 번째도)는 끝내기 대신 {@code handler}로 간다: 신호 이름(INT, TERM, HUP)과 번호. 처리기는 신호 처리 스레드에서
     * 돌므로 막지 않고 바로 돌아온다(할 일을 다른 스레드에 넘긴다). 하나만 걸 수 있다.
     *
     * @return 닫으면 원래 동작으로 돌아간다
     */
    public static Cleanups.Registration intercept(BiConsumer<String, Integer> handler) {
        INTERCEPTOR.set(handler);
        return () -> INTERCEPTOR.compareAndSet(handler, null);
    }

    private static void handle(String name) throws ReflectiveOperationException {
        Class<?> signalClass = Class.forName("sun.misc.Signal");
        Class<?> handlerClass = Class.forName("sun.misc.SignalHandler");
        Object signal = signalClass.getConstructor(String.class)
                .newInstance(name);
        Method getNumber = signalClass.getMethod("getNumber");
        InvocationHandler invocation = (proxy, method, args) -> switch (method.getName()) {
            case "handle" -> {
                onSignal(name, (Integer) getNumber.invoke(args[0]));
                yield null;
            }
            case "hashCode" -> System.identityHashCode(proxy);
            // 처리기는 자기 자신과만 같다
            case "equals" -> args[0] != null && System.identityHashCode(proxy) == System.identityHashCode(args[0]);
            case "toString" -> "kasl-dev 신호 처리(" + name + ")";
            default -> null;
        };
        Object handler = Proxy.newProxyInstance(Signals.class.getClassLoader(), new Class<?>[]{handlerClass},
                invocation);
        signalClass.getMethod("handle", signalClass, handlerClass)
                .invoke(null, signal, handler);
    }

    private static void onSignal(String name, int number) {
        BiConsumer<String, Integer> handler = INTERCEPTOR.get();
        if (handler != null) {
            handler.accept(name, number);
            return;
        }
        int exitCode = Exit.signal(number);
        if (COUNT.incrementAndGet() == 1) {
            received = name;
            // 신호 처리 스레드를 막지 않게 따로 끝낸다(두 번째 신호를 받을 수 있어야 한다)
            Thread.ofPlatform()
                    .name("kasl-dev-exit")
                    .start(() -> System.exit(exitCode));
            return;
        }
        Cleanups.global()
                .forceKill();
        Runtime.getRuntime()
                .halt(exitCode);
    }
}
