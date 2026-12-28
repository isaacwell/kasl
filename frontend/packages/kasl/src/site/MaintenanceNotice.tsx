import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useEffect, useState } from 'react';
import { type ApiClient, api } from '../api/client.ts';
import { apiKey } from '../api/query.ts';
import type { MaintenanceNotice, MaintenanceNoticeView } from '../api/types.ts';
import { formatDateTime } from '../i18n/format.ts';
import { useKaslT, useLocale } from '../i18n/react.tsx';
import { useApiUrl } from '../routing/RouterShell.tsx';
import { useHydrated } from './DataSection.tsx';

/** 시스템 점검 예정 안내의 공개 API (`MaintenanceNoticeController`). 안내 기간이면 모든 공개 페이지의 첫 HTML에 응답이 실려 온다 */
export const MAINTENANCE_NOTICE_URL = '/api/public/maintenance-notice';

/** 안내를 서버에 다시 묻는 간격 */
const REFETCH_MS = 5 * 60_000;

/** 안내를 다시 볼 간격. 열어 둔 화면에서도 시작하면 "점검 중"으로, 끝나면 사라지게 한다 */
const TICK_MS = 60_000;

/** 지금 시각(ms). 화면을 열어 둔 동안 1분마다 바뀐다 */
function useNow(): number {
  const [now, setNow] = useState(() => Date.now());
  useEffect(() => {
    const timer = window.setInterval(() => {
      setNow(Date.now());
    }, TICK_MS);
    return () => {
      window.clearInterval(timer);
    };
  }, []);
  return now;
}

export interface MaintenanceNoticeBannerProps {
  notice: MaintenanceNotice;
  /** 바깥 상자의 클래스. 기본은 머리글 아래 띠(배치 안, 내용을 덮지 않음) */
  className?: string;
  /** 안쪽 글의 클래스(공개 화면은 본문 폭에 맞춘다) */
  innerClassName?: string;
  /**
   * 이름 붙은 영역(랜드마크)으로 그릴지. 관리자 화면의 미리 보기처럼 진짜 안내와 한 화면에 함께 보이는 사본은 `false`로 둔다
   * (같은 이름의 영역이 둘이면 랜드마크 목록에서 가려낼 수 없다)
   */
  landmark?: boolean;
}

/**
 * 시스템 점검 예정 안내의 모양. 공개 화면의 안내 자리(`KaslNotices`)와 관리자 화면의 머리글 아래가 함께 쓴다.
 *
 * - 처음부터 배치 안에 있는 영역이다: 떠 있거나 내용을 덮지 않고, 닫기 버튼도 없다.
 * - 이름이 붙은 영역(`section` + `aria-label`, region 랜드마크)이고 알림 영역(`aria-live`)이 아니다: 페이지를 열 때마다 읽어 주지 않는다.
 *   화면 낭독기 사용자는 랜드마크 목록에서 찾는다.
 * - 시작 전에는 "점검 예정", 시작한 뒤에는 "점검 중"으로 적고, 끝 예정 시각이 지나면 그리지 않는다(이 기기의 시계로 1분마다 다시 본다).
 * - 시각은 언어와 관계없이 한국 시간으로 적는다. 내용은 서버가 그 언어로 적은 글만 준다(적지 않은 언어의
 *   화면에는 일시만 보인다). 그래서 둘레와 언어가 같다.
 * - 좁은 화면(320px)에서는 글이 줄을 바꿔 내려온다(가로 스크롤 없음).
 */
export function MaintenanceNoticeBanner({
  notice,
  className = 'border-warning bg-warning-surface text-text border-b',
  innerClassName = 'px-4 py-2',
  landmark = true,
}: MaintenanceNoticeBannerProps) {
  const t = useKaslT();
  const locale = useLocale();
  const now = useNow();
  const starts = Date.parse(notice.startsAt);
  const ends = Date.parse(notice.endsAt);
  if (Number.isNaN(ends) || now >= ends) return null;
  const ongoing = now >= starts;
  const start = <time dateTime={notice.startsAt}>{formatDateTime(notice.startsAt, locale)}</time>;
  const end = <time dateTime={notice.endsAt}>{formatDateTime(notice.endsAt, locale)}</time>;
  const Box = landmark ? 'section' : 'div';
  return (
    <Box
      {...(landmark ? { 'aria-label': t('kasl.maintenanceNotice.label') } : {})}
      className={className}
      data-kasl-maintenance-notice={ongoing ? 'ongoing' : 'upcoming'}
    >
      <div className={`${innerClassName} break-words`}>
        <p>
          <strong>
            {t(ongoing ? 'kasl.maintenanceNotice.ongoing' : 'kasl.maintenanceNotice.upcoming')}
          </strong>{' '}
          {ongoing ? (
            <>
              {t('kasl.maintenanceNotice.until.before')}
              {end}
              {t('kasl.maintenanceNotice.until.after')}
            </>
          ) : (
            <>
              {t('kasl.maintenanceNotice.period.before')}
              {start}
              {t('kasl.maintenanceNotice.period.middle')}
              {end}
              {t('kasl.maintenanceNotice.period.after')}
            </>
          )}
        </p>
        {notice.reason !== null && (
          <p>
            {t('kasl.maintenanceNotice.reason')} {notice.reason}
          </p>
        )}
      </div>
    </Box>
  );
}

export interface MaintenanceNoticeSlotProps {
  /** API 클라이언트. 기본은 공용 클라이언트이고 관리자 화면은 자기 클라이언트를 넘긴다 */
  client?: ApiClient;
  /**
   * 안내를 어디서 얻는지.
   * - `first-html`(기본, 공개 화면): 서버가 첫 HTML에 실어 준 응답을 쓴다. 안내가 실려 온 화면만 열어 둔 동안 5분마다 다시 묻는다: 관리자가
   *   일정을 변경하거나 취소하면 옛 안내가 "점검 중"으로 남지 않게 한다. 안내가 없던 화면은 묻지 않는다.
   * - `api`(관리자 화면, 개발 서버): 화면이 뜰 때 부르고 5분마다 다시 묻는다.
   */
  source?: 'first-html' | 'api';
  className?: string;
  innerClassName?: string;
}

/**
 * 시스템 점검 예정 안내 자리. 안내 기간(시작 전 일정 시간부터 끝 예정까지)에만 그린다. 미리 만든 HTML에는 없다(요청할 때 서버가 싣는다):
 * 이어 붙는 첫 렌더에서는 그리지 않는다.
 */
export function MaintenanceNoticeSlot({
  client = api,
  source = 'first-html',
  className,
  innerClassName,
}: MaintenanceNoticeSlotProps) {
  const apiUrl = useApiUrl();
  const url = source === 'api' ? MAINTENANCE_NOTICE_URL : apiUrl(MAINTENANCE_NOTICE_URL);
  const queryClient = useQueryClient();
  // 첫 HTML에 어느 언어의 응답이든 실려 있었는지: 서버는 안내 기간에만 싣는다. 없으면 안내가 없는 것이라 부르지 않는다
  const [seeded] = useState(() =>
    queryClient
      .getQueryCache()
      .findAll({ queryKey: [MAINTENANCE_NOTICE_URL] })
      .some((query) => query.state.data !== undefined),
  );
  const result = useQuery({
    queryKey: apiKey(url),
    queryFn: ({ signal }) => client.get<MaintenanceNoticeView>(url, { signal }),
    enabled: source === 'api' || seeded,
    retry: false,
    // 다시 묻다가 실패하면(점검이 시작돼 서버가 답하지 않는 때) 앞의 안내를 그대로 둔다
    staleTime: REFETCH_MS,
    refetchInterval: REFETCH_MS,
    // 뒤에 둔 탭은 묻지 않다가 다시 보일 때 묻는다(5분이 지났을 때만)
    refetchOnWindowFocus: true,
  });
  const hydrated = useHydrated();
  const notice = result.data?.notice ?? null;
  if (!hydrated || notice === null) return null;
  return (
    <MaintenanceNoticeBanner
      notice={notice}
      {...(className === undefined ? {} : { className })}
      {...(innerClassName === undefined ? {} : { innerClassName })}
    />
  );
}
