import { createContext, useContext } from 'react';
import { TextLink } from '../Button.tsx';
import { useKaslAdminT } from '../messages/index.ts';

/** 따라가는 단계의 지금 모습. 준비 목록을 받기 전이거나 따라가지 않으면 없다 */
export interface LaunchTrailView {
  /** 따라가는 단계의 code */
  code: string;
  label: string;
  /** 준비 목록의 차례 번호(1부터)와 단계 수. 대시보드 목록의 "N단계"와 같다 */
  number: number;
  total: number;
  /** 따라가는 단계를 마쳤는지(서버가 실제 상태에서 셈한 완료) */
  finished: boolean;
  /** 따라가는 단계에 하나 남은 일이 있는 자리. 남은 것이 하나로 정해지지 않았거나 마쳤으면 null */
  remaining: { label: string; path: string } | null;
  /** 마친 뒤 갈 다음 할 일(서버의 `next`). 없으면 null */
  next: { code: string; label: string; path: string } | null;
  /** 남은 미룬 일의 수 */
  deferred: number;
  /** 모든 단계를 마쳤는지 */
  allDone: boolean;
}

export interface LaunchTrailControl {
  view: LaunchTrailView | null;
  /** 이 단계를 따라가기 시작한다(다른 단계를 따라가던 중이면 바꾼다). 준비 목록의 [하러 가기]와 다음 할 일 링크가 부른다 */
  start: (code: string) => void;
  /** 따라가기를 끝낸다(막대의 [이 안내 닫기]) */
  end: () => void;
}

/** 따라가기의 상태. `LaunchTrailProvider`(로그인한 관리자 배치) 밖이면 null이고, 그때 막대와 다음 할 일 링크는 그리지 않는다 */
export const LaunchTrailContext = createContext<LaunchTrailControl | null>(null);

export function useLaunchTrail(): LaunchTrailControl | null {
  return useContext(LaunchTrailContext);
}

/** 대시보드의 주소. 열면 따라가기가 끝난다 */
export const LAUNCH_TRAIL_DASHBOARD_PATH = '/';

/**
 * 따라가던 단계를 마쳤을 때의 "다음 할 일" 한 줄. 막대와 저장 버튼 곁의 상태 줄(`ActionStatus`)이 같은 글과 링크를 쓴다.
 * 다음 할 일이 있으면 그 화면으로 가는 링크("다음 할 일: 〈이름〉(으)로 가기", 누르면 그 단계를 따라간다), 없으면 남은 상태를 글로
 * 적고 대시보드로 잇는다. 마치기 전이면 그 단계에 하나 남은 일이 있을 때만 그 자리로 잇는다.
 */
export function LaunchTrailNext({
  className,
  as: Tag = 'p',
}: {
  className?: string;
  /** 막대 안의 문장에 이어 붙일 때는 `span` */
  as?: 'p' | 'span';
}) {
  const t = useKaslAdminT();
  const trail = useLaunchTrail();
  const view = trail?.view ?? null;
  if (trail === null || view === null) return null;
  if (view.remaining !== null) {
    return (
      <Tag className={className} data-kasl-launch-trail-remaining="">
        <TextLink to={view.remaining.path}>
          {t('kasl.launch.trail.remaining', { label: view.remaining.label })}
        </TextLink>
      </Tag>
    );
  }
  if (!view.finished) return null;
  const { next } = view;
  if (next !== null) {
    return (
      <Tag className={className} data-kasl-launch-trail-next={next.code}>
        <TextLink
          to={next.path}
          onClick={() => {
            trail.start(next.code);
          }}
        >
          {t('kasl.launch.trail.next', { label: next.label })}
        </TextLink>
      </Tag>
    );
  }
  const text = view.allDone
    ? t('kasl.launch.trail.allDone')
    : view.deferred > 0
      ? t('kasl.launch.trail.onlyDeferred', { count: view.deferred })
      : t('kasl.launch.trail.noNext');
  return (
    <Tag className={className} data-kasl-launch-trail-next="">
      {text}{' '}
      <TextLink to={LAUNCH_TRAIL_DASHBOARD_PATH}>{t('kasl.launch.trail.toDashboard')}</TextLink>
    </Tag>
  );
}
