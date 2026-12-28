package dev.isaacwell.kasl.outbound.internal;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketAddress;
import java.util.Arrays;
import java.util.List;
import javax.net.SocketFactory;
import org.jspecify.annotations.Nullable;

/**
 * 연결할 주소만 바꾸는 소켓 팩토리. 원래 주소가 규칙에 맞으면 규칙의 주소로 TCP 연결을 열고, 맞지 않으면 그대로 연다. TLS는 이 소켓 위에서 드라이버가 원래 호스트 이름으로 시작하므로 인증서 확인은
 * 원래 주소로 한다(인증서 확인을 끄거나 바꾸지 않는다).
 *
 * <p>
 * PostgreSQL JDBC 드라이버는 {@code socketFactory}에 이 클래스 이름을, {@code socketFactoryArg}에 규칙을 쉼표로 이어 넘긴다(문자열 하나를 받는 생성자).
 * 메일(Angus Mail)은 {@code mail.smtp.socketFactory}에 객체를 넣는다.
 */
public class ConnectToSocketFactory extends SocketFactory {

    private final List<ConnectTo> rules;

    /**
     * PostgreSQL JDBC 드라이버가 부르는 생성자.
     *
     * @param rules
     *            쉼표로 이은 규칙들({@code 원래호스트:원래포트:연결호스트:연결포트})
     */
    public ConnectToSocketFactory(String rules) {
        this(Arrays.stream(rules.split(","))
                .map(String::trim)
                .filter(rule -> !rule.isEmpty())
                .map(ConnectTo::parse)
                .toList());
    }

    /**
     * 규칙으로 만든다.
     */
    public ConnectToSocketFactory(List<ConnectTo> rules) {
        this.rules = List.copyOf(rules);
    }

    /** 규칙들. */
    public List<ConnectTo> rules() {
        return rules;
    }

    /**
     * 원래 주소를 연결할 주소로 바꾼다. 맞는 규칙이 없으면 그대로 둔다. 원래 이름을 풀지 못한 주소도 이름으로 맞춘다(권장 인프라의 앱은 인터넷 없는 네트워크에 있어 바깥 이름을 풀지 못한다).
     */
    public InetSocketAddress resolve(InetSocketAddress original) {
        for (ConnectTo rule : rules) {
            if (rule.matches(original.getHostString(), original.getPort())) {
                return new InetSocketAddress(rule.connectHost(), rule.connectPort());
            }
        }
        return original;
    }

    @Override
    public Socket createSocket() {
        return new RedirectingSocket();
    }

    @Override
    public Socket createSocket(String host, int port) throws IOException {
        Socket socket = createSocket();
        socket.connect(InetSocketAddress.createUnresolved(host, port));
        return socket;
    }

    @Override
    public Socket createSocket(String host, int port, InetAddress localHost, int localPort) throws IOException {
        Socket socket = createSocket();
        socket.bind(new InetSocketAddress(localHost, localPort));
        socket.connect(InetSocketAddress.createUnresolved(host, port));
        return socket;
    }

    @Override
    public Socket createSocket(InetAddress host, int port) throws IOException {
        Socket socket = createSocket();
        socket.connect(new InetSocketAddress(host, port));
        return socket;
    }

    @Override
    public Socket createSocket(InetAddress address, int port, InetAddress localAddress, int localPort)
            throws IOException {
        Socket socket = createSocket();
        socket.bind(new InetSocketAddress(localAddress, localPort));
        socket.connect(new InetSocketAddress(address, port));
        return socket;
    }

    /**
     * 연결할 때 주소를 바꾸는 소켓.
     */
    private final class RedirectingSocket extends Socket {

        @Override
        public void connect(@Nullable SocketAddress endpoint, int timeout) throws IOException {
            if (endpoint instanceof InetSocketAddress address) {
                InetSocketAddress target = resolve(address);
                if (target.isUnresolved()) {
                    // 맞는 규칙이 없고 이름도 풀리지 않았다: 다시 풀어 본다(풀리지 않으면 Socket이 UnknownHostException을 낸다)
                    target = new InetSocketAddress(target.getHostString(), target.getPort());
                }
                super.connect(target, timeout);
                return;
            }
            super.connect(endpoint, timeout);
        }
    }
}
