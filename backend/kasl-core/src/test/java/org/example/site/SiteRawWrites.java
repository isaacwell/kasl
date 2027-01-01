package org.example.site;

import static org.springframework.web.servlet.function.RouterFunctions.route;

import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.context.annotation.Bean;
import org.springframework.web.servlet.function.RouterFunction;
import org.springframework.web.servlet.function.ServerResponse;

/**
 * 사이트가 {@code /api} 밖에 라우터 함수로 둔 쓰기 주소. 컨트롤러가 아니어서 시작 검사에 보이지 않는다.
 */
public class SiteRawWrites {

    /** 쓰기 주소. */
    public static final String PATH = "/raw-write";

    private final AtomicInteger count = new AtomicInteger();

    @Bean
    RouterFunction<ServerResponse> siteRawWriteRoutes() {
        return route().GET(PATH, request -> ServerResponse.ok()
                .build())
                .POST(PATH, request -> write())
                .PUT(PATH, request -> write())
                .PATCH(PATH, request -> write())
                .DELETE(PATH, request -> write())
                .build();
    }

    private ServerResponse write() {
        count.incrementAndGet();
        return ServerResponse.ok()
                .build();
    }

    /** 처리기가 불린 횟수. */
    public int count() {
        return count.get();
    }

    /** 센 것을 비운다. */
    public void reset() {
        count.set(0);
    }
}
