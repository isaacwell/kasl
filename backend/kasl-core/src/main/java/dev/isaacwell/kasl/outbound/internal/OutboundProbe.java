package dev.isaacwell.kasl.outbound.internal;

import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.outbound.OutboundTarget;
import dev.isaacwell.kasl.outbound.OutboundTargetProvider;
import dev.isaacwell.kasl.review.ReviewAlert;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import javax.net.SocketFactory;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.MessageSource;

/**
 * 앱 시작 때 바깥 목적지에 짧게 이어 보는 점검. TCP 연결까지만 한다(TLS 핸드셰이크와 요청은 하지 않는다). 닿지 않는 목적지가 있으면 최고관리자의 "점검 알림"에 내고 로그에 남긴다. <b>앱 시작은
 * 막지 않는다.</b>
 *
 * <p>
 * 권장 인프라에서는 앱이 인터넷 없는 네트워크에 있고 허용한 이름만 아웃바운드 프록시로 알아, 허용 목록에 없는 이름은 "이름을 풀지 못함"으로 드러난다. 권장 인프라를 쓰지 않는 사이트는 기관 방화벽에서 막힌
 * 목적지가 같은 알림으로 드러난다. 연결할 주소를 바꾸는 설정({@code kasl.outbound.connect-to})이 있으면 앱의 연결과 같은 주소로 이어 본다.
 *
 * <p>
 * 닿지 않은 목적지는 닿을 때까지 {@link #start}가 정한 간격으로 다시 이어 본다: 시작하는 순간의 짧은 장애가 앱을 다시 시작할 때까지 알림으로 남지 않게 한다. 모두 닿으면 그친다. 그 뒤에 끊긴
 * 것은 보지 않는다(쓰는 기능이 저마다 오류를 낸다).
 */
public final class OutboundProbe implements AutoCloseable {

    /** 목적지 하나의 문제를 적는 글의 메시지 키: 쓰임, 주소, 까닭. */
    public static final String ITEM_KEY = "kasl.review.alert.outbound-unreachable.item";

    /** 까닭의 메시지 키 앞부분: {@code name}(이름을 풀지 못함), {@code timeout}(시간 초과), {@code connect}(연결 실패). */
    public static final String PROBLEM_KEY = "kasl.review.alert.outbound-unreachable.problem.";

    private static final Logger log = LoggerFactory.getLogger(OutboundProbe.class);

    private final List<OutboundTargetProvider> providers;

    private final SocketFactory sockets;

    private final Duration timeout;

    private volatile List<Failure> failures = List.of();

    private volatile @Nullable Thread worker;

    /**
     * 만든다.
     *
     * @param providers
     *            목적지를 내놓는 빈들
     * @param connectTo
     *            연결할 주소를 바꾸는 소켓 팩토리. 없으면 그대로 잇는다
     * @param timeout
     *            목적지 하나의 연결 시간 제한
     */
    public OutboundProbe(List<OutboundTargetProvider> providers, @Nullable ConnectToSocketFactory connectTo,
            Duration timeout) {
        this.providers = List.copyOf(providers);
        this.sockets = connectTo != null ? connectTo : SocketFactory.getDefault();
        this.timeout = timeout;
    }

    /**
     * 등록된 목적지를 읽을 수 있고 쓰임의 이름이 문구 사전에 있는지 본다. 이어 보지는 않는다. 앱이 시작할 때 부른다: 이름이 없거나 주소를 읽지 못하는 것은 연결이 막혔을 때에야 드러나면 늦다.
     *
     * @param messages
     *            문구 사전
     * @throws IllegalStateException
     *             읽지 못하거나 이름이 없는 목적지가 있을 때
     */
    public void verify(MessageSource messages) {
        for (OutboundTargetProvider provider : providers) {
            List<OutboundTarget> targets;
            try {
                targets = provider.outboundTargets();
            } catch (RuntimeException e) {
                throw new IllegalStateException(
                        "외부 주소(OutboundTargetProvider)를 읽지 못했습니다. 주소 설정이 https://로 시작하고 호스트가 있는지 "
                                + "확인하세요. " + e.getMessage() + " (" + provider.getClass()
                                        .getName()
                                + ")",
                        e);
            }
            for (OutboundTarget target : targets) {
                if (messages.getMessage(target.labelKey(), null, null, KaslLocales.ADMIN_LOCALE) == null) {
                    throw new IllegalStateException("외부 주소 " + target.address()
                            + "의 이름(OutboundTarget의 첫 인자)이 문구 사전에 없습니다. 사이트 사전(messages/site…)에 문구를 두세요: "
                            + target.labelKey());
                }
            }
        }
    }

    /**
     * 닿지 않은 목적지 하나.
     *
     * @param target
     *            목적지
     * @param problem
     *            까닭({@code name}, {@code timeout}, {@code connect})
     */
    public record Failure(OutboundTarget target, String problem) {
    }

    /**
     * 모든 목적지에 이어 본다(쓰임과 주소가 같으면 한 번). 결과를 바꿔 두고 돌려준다.
     */
    public List<Failure> probe() {
        Set<OutboundTarget> targets = new LinkedHashSet<>();
        for (OutboundTargetProvider provider : providers) {
            targets.addAll(provider.outboundTargets());
        }
        List<Failure> found = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        for (OutboundTarget target : targets) {
            if (!seen.add(target.labelKey() + " " + target.address())) {
                continue;
            }
            String problem = connect(target);
            if (problem != null) {
                log.warn("바깥 목적지에 연결할 수 없습니다: {} ({})", target.address(), problem);
                found.add(new Failure(target, problem));
            }
        }
        failures = List.copyOf(found);
        return failures;
    }

    /**
     * 닿지 않은 목적지에만 다시 이어 보고 남은 것을 돌려준다.
     */
    public List<Failure> retryFailures() {
        List<Failure> remaining = new ArrayList<>();
        for (Failure failure : failures) {
            String problem = connect(failure.target());
            if (problem == null) {
                log.info("바깥 목적지에 다시 연결할 수 있습니다: {}", failure.target()
                        .address());
            } else {
                remaining.add(new Failure(failure.target(), problem));
            }
        }
        failures = List.copyOf(remaining);
        return failures;
    }

    /**
     * 다른 스레드에서 한 번 이어 보고, 닿지 않은 것이 있으면 모두 닿을 때까지 그 간격으로 다시 이어 본다. {@link #close()}가 멈춘다.
     */
    public void start(Duration retryInterval) {
        worker = Thread.ofVirtual()
                .name("kasl-outbound-probe")
                .start(() -> {
                    probe();
                    try {
                        while (!failures.isEmpty()) {
                            Thread.sleep(retryInterval);
                            retryFailures();
                        }
                    } catch (InterruptedException e) {
                        // 앱이 내려간다
                        Thread.currentThread()
                                .interrupt();
                    }
                });
    }

    /** 다시 이어 보기를 멈춘다. */
    @Override
    public void close() {
        Thread running = worker;
        if (running != null) {
            running.interrupt();
        }
    }

    private @Nullable String connect(OutboundTarget target) {
        try (Socket socket = sockets.createSocket()) {
            socket.connect(new InetSocketAddress(target.host(), target.port()), (int) timeout.toMillis());
            return null;
        } catch (UnknownHostException e) {
            return "name";
        } catch (SocketTimeoutException e) {
            return "timeout";
        } catch (IOException e) {
            return "connect";
        }
    }

    /** 마지막으로 이어 본 결과의 닿지 않은 목적지들. */
    public List<Failure> failures() {
        return failures;
    }

    /**
     * 점검 알림. 닿지 않은 목적지가 있으면 하나의 알림에 "쓰임 주소(까닭)"를 이어 적는다.
     */
    public List<ReviewAlert> reviewAlerts(MessageSource messages) {
        List<Failure> current = failures;
        if (current.isEmpty()) {
            return List.of();
        }
        String items = current.stream()
                .map(failure -> messages.getMessage(ITEM_KEY,
                        new Object[]{label(messages, failure.target()), failure.target()
                                .address(),
                                messages.getMessage(PROBLEM_KEY + failure.problem(), null, KaslLocales.ADMIN_LOCALE)},
                        KaslLocales.ADMIN_LOCALE))
                .collect(Collectors.joining("; "));
        return List.of(new ReviewAlert(OutboundReviewAlertType.UNREACHABLE, "found", current.size(), null,
                List.of(current.size(), items)));
    }

    /** 쓰임의 이름. 시작할 때 없던 목적지라 문구가 없으면 메시지 키 그대로다: 이름 때문에 알림이 빠지지 않게 한다. */
    private static String label(MessageSource messages, OutboundTarget target) {
        return Objects.requireNonNullElse(messages.getMessage(target.labelKey(), null, target.labelKey(),
                KaslLocales.ADMIN_LOCALE), target.labelKey());
    }
}
