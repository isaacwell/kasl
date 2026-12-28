package dev.isaacwell.kasl.publishing.internal;

/**
 * 지금 스레드가 <b>누구에게나 나가는 응답</b>을 만드는 중인지. 코어가 공개 노출의 길목에서 연다: 공개 API의 읽기({@code GET}·{@code HEAD}
 * {@code /api/public/**}), {@code /api} 밖의 모든 요청(공개 주소의 첫 HTML과 레이아웃 데이터, sitemap, RSS, 사이트가 {@code /api} 밖에 둔 컨트롤러). 이
 * 동안에는 회원만 보는 글의 테이블을 읽을 수 없다({@link MembersOnlyTables}, {@link MembersOnlyDataSource}).
 *
 * <p>
 * 겹쳐 열 수 있다(요청 필터가 연 범위 안에서 sitemap을 만드는 경우 등). 연 쪽이 {@code finally}에서 닫는다. Spring이 관리하는 실행기({@code @Async}, 앱의 작업
 * 실행기)로 넘긴 일에는 작업 장식({@link #propagate})이 범위를 이어 준다.
 *
 * <pre>
 * PublicExposure.enter();
 * try {
 *     entries = provider.sitemapEntries(locale);
 * } finally {
 *     PublicExposure.exit();
 * }
 * </pre>
 */
public final class PublicExposure {

    private static final ThreadLocal<int[]> DEPTH = ThreadLocal.withInitial(() -> new int[1]);

    private PublicExposure() {
    }

    /**
     * 공개 노출 범위를 한 겹 연다.
     */
    public static void enter() {
        DEPTH.get()[0]++;
    }

    /**
     * 연 범위를 한 겹 닫는다.
     */
    public static void exit() {
        int[] depth = DEPTH.get();
        depth[0]--;
        if (depth[0] <= 0) {
            DEPTH.remove();
        }
    }

    /**
     * 지금 스레드가 공개 노출 범위 안에 있는지.
     */
    public static boolean active() {
        return DEPTH.get()[0] > 0;
    }

    /**
     * 다른 스레드로 넘길 일에 지금의 범위를 잇는다(Spring의 {@code TaskDecorator}). 범위 안에서 넘긴 일은 그 스레드에서도 범위 안에서 돈다. 범위 밖이면 일을 그대로 돌려준다.
     *
     * @param task
     *            넘길 일
     * @return 범위를 이은 일
     */
    public static Runnable propagate(Runnable task) {
        if (!active()) {
            return task;
        }
        return () -> {
            enter();
            try {
                task.run();
            } finally {
                exit();
            }
        };
    }
}
