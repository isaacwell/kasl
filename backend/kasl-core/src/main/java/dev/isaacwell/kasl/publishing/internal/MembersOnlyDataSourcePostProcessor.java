package dev.isaacwell.kasl.publishing.internal;

import javax.sql.DataSource;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.config.BeanPostProcessor;

/**
 * 앱의 {@link DataSource} 빈을 {@link MembersOnlyDataSource}로 감싼다. 감싼 뒤에도 {@code unwrap}·{@code DataSourceUnwrapper}로 원래
 * 데이터 소스(Hikari)를 찾는다. 공개 노출 범위 밖에서는 SQL을 보지 않으므로 스키마 변경({@code migrate} 모드), 예약 작업, 관리자 API는 그대로 지난다.
 *
 * <p>
 * 다른 후처리기보다 먼저 만들어지므로 막을 테이블은 처음 쓸 때 꺼낸다.
 */
public final class MembersOnlyDataSourcePostProcessor implements BeanPostProcessor {

    private final ObjectProvider<MembersOnlyTables> tables;

    /**
     * @param tables
     *            막을 테이블. 처음 쓸 때 꺼낸다
     */
    public MembersOnlyDataSourcePostProcessor(ObjectProvider<MembersOnlyTables> tables) {
        this.tables = tables;
    }

    @Override
    public Object postProcessAfterInitialization(Object bean, String beanName) {
        if (bean instanceof DataSource dataSource && !(bean instanceof MembersOnlyDataSource)) {
            return new MembersOnlyDataSource(dataSource, tables);
        }
        return bean;
    }
}
