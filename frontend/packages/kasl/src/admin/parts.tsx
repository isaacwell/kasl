import { useKaslAdminT } from './messages/index.ts';
import { isApiError } from '../api/errors.ts';
import { type ReactNode, createContext, useContext, useLayoutEffect, useRef } from 'react';
import { focusByCode } from '../headless/a11y/focus.tsx';
import { PageHeading, useBodyRevealed } from '../routing/RouterShell.tsx';
import { Breadcrumb } from '../ui/Breadcrumb.tsx';
import { Button, LinkButton } from '../ui/Button.tsx';
import { ArrowLeftIcon, ErrorIcon } from '../ui/icons.tsx';
import { HelpParagraph, type LegalBasisInfo } from '../ui/form.tsx';

// 관리자 화면에서 쓰는 탭의 이름. 구현은 공용 기본 UI(`@isaacwell/kasl/ui`)의 `Tabs`다
export { Tabs as AdminTabs } from '../ui/Tabs.tsx';

/** 하위 화면의 부모 화면: 메뉴 이름과 주소 */
export interface ParentPage {
  label: string;
  to: string;
}

/** 감싼 본문이 보이는지(`WhenSettled`). 그 안의 `PageHeader`가 이것으로 스크롤 복원·초점을 미룬다. 밖에서는 참 */
const SettledContext = createContext(true);

/**
 * 이 부품이 놓인 본문이 보이는지(`WhenSettled` 밖이면 늘 참). 감춘 동안(`hidden`)에는 초점을 옮길 수 없고 스크롤 위치도 맞지
 * 않으므로, 마운트 때 초점·스크롤을 옮기는 구역(주소의 `#`로 온 구역 등)은 이것이 참이 된 뒤에 한다
 */
export function useBodyShown(): boolean {
  return useContext(SettledContext);
}

export interface PageHeaderProps {
  /** 페이지 제목. `<h1>`이 되고 페이지 이동 뒤 초점을 받는다 */
  title: string;
  /** 제목 아래의 한두 문장 설명 */
  description?: ReactNode;
  /** 설명 끝의 (?)로 펼치는 보조 설명(배경, 자세한 이유). `description`이 있어야 보인다 */
  descriptionMore?: ReactNode;
  /** 설명 끝의 [관련 법령] 버튼. `description`이 있어야 보인다 */
  descriptionBasis?: LegalBasisInfo | undefined;
  /** 이 화면의 주된 동작(새 글 등). 제목 오른쪽 한 곳에 둔다 */
  actions?: ReactNode;
  /**
   * 하위 화면이면 부모 화면. 제목 위에 경로(현재 위치)를, 제목 오른쪽에 [← {부모}(으)로 돌아가기]를 그린다
   */
  parent?: ParentPage | undefined;
}

/**
 * 페이지 제목 영역. 모든 관리자 화면의 본문은 이것으로 시작한다(`<h1>` 하나, KWCAG 6.4.2).
 * 본문(데이터 포함)이 그려질 때만 쓴다. 불러오는 중에는 `LoadingState`를 쓴다.
 *
 * - 최상위 메뉴 화면: 제목만. 하위 화면으로 가는 길은 본문의 안내 상자에 둔다(예: 감사 로그의 봉인 상태 상자).
 * - 하위 화면(`parent`): 제목 위에 경로, 제목 오른쪽에 부모 화면으로 가는 링크(`BackLink`). 브라우저 기록이 아니라 늘 부모 화면이다.
 */
export function PageHeader({
  title,
  description,
  descriptionMore,
  descriptionBasis,
  actions,
  parent,
}: PageHeaderProps) {
  const t = useKaslAdminT();
  const ready = useContext(SettledContext);
  return (
    <div className="border-line mb-8 flex flex-col gap-2 border-b pb-5">
      {parent !== undefined && (
        <Breadcrumb
          label={t('kasl.admin.breadcrumb')}
          items={[{ label: parent.label, to: parent.to }, { label: title }]}
          className="text-sm"
        />
      )}
      {/* 320px에서도 넘치지 않게: 제목은 긴 낱말도 줄을 바꾸고, 동작 줄은 폭을 넘지 않으며 그 안의 버튼 글도 줄을 바꾼다 */}
      <div className="flex flex-wrap items-end justify-between gap-4">
        <div className="flex min-w-0 flex-col gap-1.5">
          <PageHeading ready={ready} className="text-2xl font-bold tracking-tight wrap-anywhere">
            {title}
          </PageHeading>
          {description !== undefined && (
            <HelpParagraph
              className="text-text-muted"
              subject={title}
              moreHelp={descriptionMore}
              basis={descriptionBasis}
            >
              {description}
            </HelpParagraph>
          )}
        </div>
        {(actions !== undefined || parent !== undefined) && (
          <div className="flex max-w-full min-w-0 flex-wrap gap-2">
            {actions}
            {parent !== undefined && <BackLink {...parent} />}
          </div>
        )}
      </div>
    </div>
  );
}

/**
 * 부모 화면으로 돌아가는 링크: [← {부모}(으)로 돌아가기]. 조사는 받침에 맞춰 고른다(문구 사전의 `(으)로`).
 * 보조 버튼 모양의 링크다(페이지를 옮기므로 버튼이 아니라 링크).
 */
export function BackLink({ label, to }: ParentPage) {
  const t = useKaslAdminT();
  return (
    <LinkButton to={to} className="max-w-full text-start">
      <ArrowLeftIcon className="size-4 shrink-0 rtl:rotate-180" />
      {t('kasl.admin.backTo', { parent: label })}
    </LinkButton>
  );
}

export interface EmptyStateProps {
  /** 무엇이 없는지 ("아직 공지가 없습니다") */
  title: string;
  description?: ReactNode;
  /** 다음 할 일 (보통 [새 공지] 같은 버튼 하나) */
  action?: ReactNode;
}

/** 빈 상태. 없다는 사실만이 아니라 다음에 할 일을 함께 보인다 (`design-guide-kasl.md` 4절). */
export function EmptyState({ title, description, action }: EmptyStateProps) {
  return (
    <div className="border-line-strong rounded-card flex flex-col items-center gap-3 border border-dashed px-4 py-10 text-center">
      <p className="text-lg font-bold">{title}</p>
      {description !== undefined && <p className="text-text-muted">{description}</p>}
      {action}
    </div>
  );
}

export interface ErrorStateProps {
  /** 무엇이 안 됐는지. 기본은 `error`의 종류에 맞는 제목, 없으면 "내용을 불러오지 못했습니다" */
  title?: string;
  /** 무엇을 하면 되는지. 기본은 `error`의 종류에 맞는 안내, 없으면 다시 시도 안내 */
  description?: ReactNode;
  /**
   * 실패한 조회의 오류(`query.error`). 주면 종류에 맞게 안내한다: 없음(404)은 삭제·휴지통 안내,
   * 권한 없음(403)은 권한 안내이고 둘 다 [다시 시도]를 그리지 않는다(다시 불러도 같다). 연결 문제는 연결 확인 안내,
   * 서버 오류는 추적 번호를 함께 보인다
   */
  error?: unknown;
  /** 주면 [다시 시도] 버튼을 그린다 */
  onRetry?: () => void;
  /**
   * 목록 등 돌아갈 화면. 주면 [목록으로 돌아가기] 링크를 그린다: 없는 글의 편집 화면에서도 갈 곳이 있게 한다
   */
  backTo?: string;
}

type ErrorStateKind = 'not-found' | 'forbidden' | 'network' | 'other';

function errorStateKind(error: unknown): ErrorStateKind {
  if (!isApiError(error)) return 'other';
  if (error.kind === 'not-found' || error.kind === 'forbidden' || error.kind === 'network') {
    return error.kind;
  }
  return 'other';
}

/**
 * 오류 상태. 내용 자리에 그린다. `role="alert"`라 나타날 때 읽힌다.
 * 원인만이 아니라 무엇을 하면 되는지를 글로 적는다.
 *
 * 대화상자 안에서 [다시 시도]를 누르면 이 부품이 사라지므로 초점을 대화상자로 옮긴다: 그대로 두면 초점이 문서로 빠져 Esc와 Tab이
 * 대화상자에 닿지 않는다. 사라지는 그 커밋 안에서 옮겨, 이어서 뜨는 본인 확인 대화상자가 닫힐 때 돌아올 자리도 대화상자가 된다.
 */
export function ErrorState({ title, description, error, onRetry, backTo }: ErrorStateProps) {
  const t = useKaslAdminT();
  const kind = errorStateKind(error);
  const traceId = isApiError(error) ? error.traceId : undefined;
  const fallbackTitle =
    kind === 'not-found'
      ? t('kasl.state.notFoundTitle')
      : kind === 'forbidden'
        ? t('kasl.state.forbiddenTitle')
        : t('kasl.state.errorTitle');
  const fallbackBody =
    kind === 'not-found'
      ? t('kasl.state.notFoundBody')
      : kind === 'forbidden'
        ? t('kasl.state.forbiddenBody')
        : kind === 'network'
          ? t('kasl.state.networkBody')
          : traceId === undefined
            ? t('kasl.state.errorBody')
            : t('kasl.state.errorBodyTrace', { traceId });
  const retry = kind === 'not-found' || kind === 'forbidden' ? undefined : onRetry;
  const ref = useRef<HTMLDivElement>(null);
  useLayoutEffect(() => {
    const area = ref.current;
    return () => {
      if (area?.contains(document.activeElement) !== true) return;
      const dialog = area.closest<HTMLElement>('[role="dialog"], [role="alertdialog"]');
      if (dialog !== null) focusByCode(dialog);
    };
  }, []);
  return (
    <div
      ref={ref}
      role="alert"
      className="border-danger bg-danger-surface rounded-card flex flex-col items-start gap-3 border p-4"
    >
      <p className="text-danger flex items-center gap-2 text-lg font-bold">
        <ErrorIcon className="size-6 shrink-0" />
        {title ?? fallbackTitle}
      </p>
      <p>{description ?? fallbackBody}</p>
      {(retry !== undefined || backTo !== undefined) && (
        <div className="flex flex-wrap gap-2">
          {retry !== undefined && <Button onClick={retry}>{t('kasl.state.retry')}</Button>}
          {backTo !== undefined && (
            <LinkButton to={backTo}>{t('kasl.state.backToList')}</LinkButton>
          )}
        </div>
      )}
    </div>
  );
}

export interface WhenSettledProps {
  /** 첫 조회가 모두 왔는지(`useFirstLoadsSettled`) */
  settled: boolean;
  children?: ReactNode;
}

/**
 * 화면의 첫 조회들이 모두 올 때까지 본문을 감추고 불러오는 중을 보인다. `settled`는 `useFirstLoadsSettled`로 얻는다.
 * 감춘 동안에도 본문은 마운트되어 구역들이 불러온다. 보일 때는 `display: contents`라 틀의 배치(간격)는 그대로다.
 * 그 안의 `PageHeader`는 보인 뒤에야 뒤로 가기의 스크롤을 복원하고 `<h1>`로 초점을 옮긴다(감춘 짧은 문서에 복원하면 위치가 잘린다).
 * 주 조회를 기다리는 동안에도 이것을 `settled={false}`로 그리면 불러오는 중이 한 번만 마운트된다(화면 낭독기가 두 번 읽지 않는다).
 *
 * ```tsx
 * const settled = useFirstLoadsSettled(!list.isPending);
 * if (list.isPending) return <WhenSettled settled={false} />;
 * return <WhenSettled settled={settled}><PageHeader … />…</WhenSettled>;
 * ```
 */
export function WhenSettled({ settled, children }: WhenSettledProps) {
  const revealed = useBodyRevealed();
  // 보인 커밋에서 감싸개에 알린다: 머리말이 이 밖에 있으면(대시보드) 뒤로 가기의 스크롤 복원이 감춘 짧은 문서에서 이미 잘렸다.
  // 머리말이 안에 있으면 복원이 아직이라 알려도 하는 일이 없다
  useLayoutEffect(() => {
    if (settled) revealed();
  }, [settled, revealed]);
  return (
    <>
      {!settled && <LoadingState />}
      <div className={settled ? 'contents' : undefined} hidden={!settled}>
        <SettledContext.Provider value={settled}>{children}</SettledContext.Provider>
      </div>
    </>
  );
}

export interface LoadingStateProps {
  /** 무엇을 불러오는지. 기본 "불러오는 중" */
  label?: string;
}

/**
 * 불러오는 중. `role="status"`로 한 번 읽힌다. 초점은 옮기지 않는다(곧 사라지는 요소다).
 * 내용이 들어올 자리의 높이를 미리 잡아 화면이 밀리지 않게 한다. 도는 표시는 "움직임 줄이기"에서 멈춘다.
 */
export function LoadingState({ label }: LoadingStateProps) {
  const t = useKaslAdminT();
  return (
    <div role="status" className="text-text-muted flex min-h-40 items-center justify-center gap-3">
      <span
        aria-hidden="true"
        className="border-line-strong border-t-primary size-6 rounded-full border-4 motion-safe:animate-spin"
      />
      {label ?? t('kasl.state.loading')}
    </div>
  );
}
