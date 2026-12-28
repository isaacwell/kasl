package dev.isaacwell.kasl.autoconfigure.internal;

import com.zaxxer.hikari.HikariDataSource;
import dev.isaacwell.kasl.outbound.internal.ConnectToSocketFactory;
import dev.isaacwell.kasl.outbound.internal.OutboundProperties;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import javax.sql.DataSource;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.jdbc.DataSourceUnwrapper;
import org.springframework.core.env.Environment;
import org.springframework.mail.javamail.JavaMailSenderImpl;

/**
 * 연결할 주소를 바꾸는 설정({@code kasl.outbound.connect-to})을 DB 연결 풀과 메일 발송기에 넣는다. 빈을 바꾸지 않고 연결 속성만 더한다.
 *
 * <ul>
 * <li>PostgreSQL(Hikari): 드라이버의 {@code socketFactory}·{@code socketFactoryArg}. TLS 확인은 드라이버가 원래 호스트로 한다.
 * <li>메일(Angus Mail): {@code mail.<프로토콜>.socketFactory}에 객체를 넣고, 다른 소켓으로 돌아가지 않게
 * ({@code socketFactory.fallback=false}), 인증서의 이름을 원래 호스트로 확인하게({@code ssl.checkserveridentity=true}) 한다.
 * </ul>
 *
 * <p>
 * 다른 후처리기보다 먼저 만들어지므로 설정 빈을 받지 않고 환경에서 직접 읽는다.
 */
public final class OutboundConnectToPostProcessor implements BeanPostProcessor {

    private final Environment environment;

    private @Nullable OutboundProperties properties;

    public OutboundConnectToPostProcessor(Environment environment) {
        this.environment = environment;
    }

    @Override
    public Object postProcessAfterInitialization(Object bean, String beanName) {
        if (bean instanceof DataSource source) {
            // 회원 전용 테이블 검사(MembersOnlyDataSource)가 먼저 감쌌어도 안의 Hikari를 찾는다
            HikariDataSource dataSource = DataSourceUnwrapper.unwrap(source, HikariDataSource.class);
            if (dataSource != null) {
                Map<String, String> connection = properties().postgresConnectionProperties(dataSource.getJdbcUrl());
                connection.forEach(dataSource::addDataSourceProperty);
            }
        } else if (bean instanceof JavaMailSenderImpl mail) {
            ConnectToSocketFactory factory = properties().socketFactory();
            if (factory != null) {
                String protocol = mail.getProtocol();
                String prefix = "mail." + (protocol == null ? "smtp" : protocol);
                Properties props = mail.getJavaMailProperties();
                props.put(prefix + ".socketFactory", factory);
                props.put(prefix + ".socketFactory.fallback", "false");
                props.put(prefix + ".ssl.checkserveridentity", "true");
            }
        }
        return bean;
    }

    private OutboundProperties properties() {
        OutboundProperties current = properties;
        if (current == null) {
            current = Binder.get(environment)
                    .bind("kasl.outbound", Bindable.of(OutboundProperties.class))
                    .orElseGet(() -> new OutboundProperties(List.of()));
            properties = current;
        }
        return current;
    }
}
