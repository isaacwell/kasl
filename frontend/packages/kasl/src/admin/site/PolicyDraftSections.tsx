import { useKaslAdminT } from '../messages/index.ts';
import { useQuery } from '@tanstack/react-query';
import { useId, useMemo, useRef, useState } from 'react';
import { isConflict } from '../../api/errors.ts';
import { apiKey } from '../../api/query.ts';
import type { RenderedHtml } from '../../api/rendered-html.ts';
import type { PolicyDocumentDetail, PolicySection } from '../../api/types.ts';
import { ActionStatus, useActionStatus } from '../ActionStatus.tsx';
import { ConfirmDialog } from '../AdminDialog.tsx';
import { Button } from '../Button.tsx';
import { useFocusAfterRender } from '../../headless/a11y/focus.tsx';
import { FILL_IN_WHOLE } from '../../editor/fill-in-count.ts';
import { useVerticalOverflow } from '../overflow.ts';
import { Notice } from '../Notice.tsx';
import { ErrorState, LoadingState } from '../parts.tsx';
import { StatusBadge } from '../StatusBadge.tsx';
import { PolicyDiffTable } from '../../ui/diff/PolicyDiff.tsx';
import { diffPolicy, policyBlocks } from '../../ui/diff/policy-diff.ts';
import { EDIT_QUERY, policySectionsUrl, useSiteApi } from './site-api.ts';

type T = ReturnType<typeof useKaslAdminT>;

/**
 * 출력본의 작성할 자리(`[작성 필요: …]`)를 편집기와 같은 모양(`kasl-fill-in`, 색과 점선)으로 칠한다.
 * 태그를 넘는 자리는 칠하지 않는다(글 안의 자리만).
 */
export function markFillIns(html: RenderedHtml): RenderedHtml {
  const marked = html.replace(
    new RegExp(FILL_IN_WHOLE.source.replace('[^\\]]', '[^\\]<]'), 'g'),
    (whole) => `<mark class="kasl-fill-in">${whole}</mark>`,
  );
  // eslint-disable-next-line kasl/no-rendered-html-cast -- 출력본의 글자를 고정된 태그로 감싸기만 한다. 밖에서 온 글자를 더하지 않는다
  return marked as RenderedHtml;
}

const headingOf = (section: PolicySection, t: T) =>
  section.heading === '' ? t('kasl.policy.sections.preamble') : section.heading;

interface DiffTableProps {
  /** 지금 본문 */
  before: string;
  /** 바뀔 본문 */
  after: string;
  caption: string;
  captionId?: string;
  /** 뒤 열의 이름. 기본 "다시 만든 내용" */
  afterLabel?: string;
}

/** 두 본문의 차이(달라진 줄만). 확인 창에만 쓰므로 구분은 앞으로 할 일로 적는다 */
function SectionDiff({ before, after, caption, captionId, afterLabel }: DiffTableProps) {
  const t = useKaslAdminT();
  const rows = useMemo(
    () =>
      diffPolicy(policyBlocks(before), policyBlocks(after)).filter((row) => row.change !== 'same'),
    [before, after],
  );
  return (
    <div data-kasl-section-diff="">
      <PolicyDiffTable
        rows={rows}
        caption={caption}
        {...(captionId === undefined ? {} : { captionId })}
        beforeLabel={t('kasl.policy.sections.diff.before')}
        afterLabel={afterLabel ?? t('kasl.policy.sections.diff.after')}
        pending
      />
    </div>
  );
}

/**
 * 대화상자 안의 차이표. 항목 다시 만들기, 전체 바꾸기, 이름만 변경 도우미가 함께 쓴다. 대화상자의 설명(`description`)이 아니라
 * 내용(`children`)에 둔다: 설명은 열릴 때 통째로 읽힌다. 표가 길면 표만 따로 스크롤해 버튼 줄이 늘 보이고, 넘칠 때만 상자가 초점을 받아 키보드로 스크롤한다(WCAG 2.1.1).
 */
export function PolicyDiffBox({
  className = '',
  ...props
}: Omit<DiffTableProps, 'captionId'> & {
  /** 최대 높이. 대화상자의 바로 아래 자식이면 남은 높이만큼 줄어들어 필요 없다 */
  className?: string;
}) {
  const boxRef = useRef<HTMLDivElement>(null);
  const captionId = useId();
  const scrollable = useVerticalOverflow(boxRef);
  return (
    <div
      ref={boxRef}
      className={`border-line rounded-card min-h-32 overflow-y-auto border p-2 ${className}`.trim()}
      {...(scrollable ? { role: 'region', tabIndex: 0, 'aria-labelledby': captionId } : {})}
      data-kasl-policy-diff-box=""
    >
      <SectionDiff {...props} captionId={captionId} />
    </div>
  );
}

interface SectionsProps {
  detail: PolicyDocumentDetail;
  /** 서버가 준 새 상세(다시 만든 본문) */
  onRegenerated: (detail: PolicyDocumentDetail) => void;
  /** 다른 관리자가 먼저 고쳐 최신 내용을 다시 불러온다 */
  onReload: () => void;
}

/**
 * 초안의 항목(제목 h2마다)과 "이 항목 다시 만들기". "변경되는 항목만 선택해 반영" 화면(`PolicySectionsPage`)의 본문이다.
 *
 * 현재 답과 설정으로 그 항목만 새로 만든다. 다시 만들면 달라지는 항목은 지금 내용과 새 내용의 차이를 보이고 넣을지 확인을 받는다.
 * 초안에 없는 템플릿의 항목(시행한 뒤 설정이 바뀌어 새로 생긴 조 등)은 넣을 자리에 끼워 보이고 넣게 한다.
 * 지금의 템플릿에 같은 제목이 없는 항목은 다시 만들 수 없고 그 이유를 보인다: 설정이 바뀌어 템플릿에서 없어진 항목과, 직접 더하거나
 * 제목을 바꾼 항목은 다른 글로 알린다. 템플릿에서 없어진 항목은 지울 수 있다(뒤 항목의 번호를 맞추는 규칙은 서버의
 * `PolicyDocuments.removeSection`에 있다). 직접 더한 항목은 화면이 지우지 않는다.
 * 새로 만들어도 같은 항목은 "변경 없음"만 적고 버튼을 두지 않는다. 결과는 그 항목의 상태 줄이 알리고, 누른 버튼이 사라지므로 초점은
 * 그 항목의 이름으로 옮긴다. 항목을 지웠으면 그 자리에 온 항목(마지막이었으면 앞 항목)으로 초점을 옮기고 결과도 그 항목에 보인다.
 */
export function PolicyDraftSections({ detail, onRegenerated, onReload }: SectionsProps) {
  const t = useKaslAdminT();
  const api = useSiteApi();
  const status = useActionStatus();
  const [confirming, setConfirming] = useState<PolicySection | null>(null);
  const [last, setLast] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const listRef = useRef<HTMLUListElement>(null);
  const focusAfterRender = useFocusAfterRender();
  const sections = useQuery({
    queryKey: apiKey(policySectionsUrl(detail.id)),
    queryFn: ({ signal }) => api.policySections(detail.id, signal),
    ...EDIT_QUERY,
  });

  if (sections.isPending) return <LoadingState />;
  if (sections.isError) return <ErrorState onRetry={() => void sections.refetch()} />;
  const view = sections.data;

  const change = (section: PolicySection) => {
    if (busy) return;
    const heading = headingOf(section, t);
    const at = view.sections.indexOf(section);
    const removing = section.state === 'RETIRED';
    setBusy(true);
    setLast(section.heading);
    status.start(t('kasl.content.working'));
    const request = { heading: section.heading, lockVersion: view.lockVersion };
    (removing
      ? api.removePolicySection(detail.id, request)
      : api.regeneratePolicySection(detail.id, request)
    )
      .then(
        async (next) => {
          onRegenerated(next);
          const { data: latest } = await sections.refetch();
          // 지운 항목은 줄이 없어진다: 결과를 초점이 옮겨 갈 항목에 보인다
          const landing = latest?.sections[Math.min(at, latest.sections.length - 1)];
          if (removing && landing !== undefined) setLast(landing.heading);
          status.succeed((time) =>
            t(
              removing
                ? 'kasl.policy.sections.removed'
                : section.state === 'MISSING'
                  ? 'kasl.policy.sections.inserted'
                  : 'kasl.policy.sections.done',
              { time, heading },
            ),
          );
          // 내용이 같아져 누른 버튼이 사라진다. 지웠으면 그 자리에 온 항목(마지막이었으면 앞 항목)의 이름으로 옮긴다
          focusAfterRender(() => {
            const rows = listRef.current?.children;
            const row = rows?.[Math.min(at, rows.length - 1)];
            return row?.querySelector<HTMLElement>('[tabindex="-1"]') ?? null;
          });
        },
        (error: unknown) => {
          if (isConflict(error)) {
            onReload();
            void sections.refetch();
          }
          status.fail(error, { as: 'action', reloaded: isConflict(error) });
        },
      )
      .finally(() => {
        setBusy(false);
        setConfirming(null);
      });
  };

  const tools = (section: PolicySection) => {
    const heading = headingOf(section, t);
    const unavailable = section.regeneratedHtml === null;
    const missing = section.state === 'MISSING';
    return (
      <div className="flex flex-col gap-2" data-kasl-section-tools="">
        <div className="flex flex-wrap items-center gap-2">
          {missing && <StatusBadge tone="info">{t('kasl.policy.sections.missing')}</StatusBadge>}
          {section.edited && (
            <StatusBadge tone="neutral">{t('kasl.policy.sections.edited')}</StatusBadge>
          )}
          {section.placeholders > 0 && (
            <StatusBadge tone="warning">
              {t('kasl.policy.sections.fillIns', { count: section.placeholders })}
            </StatusBadge>
          )}
          <span className="text-text-muted text-help">
            {t(
              unavailable
                ? section.state === 'RETIRED'
                  ? 'kasl.policy.sections.retired'
                  : 'kasl.policy.sections.unavailable'
                : missing
                  ? 'kasl.policy.sections.missing.help'
                  : section.differs
                    ? 'kasl.policy.sections.differs'
                    : 'kasl.policy.sections.same',
            )}
          </span>
        </div>
        {section.differs && !unavailable && (
          <p>
            <Button
              size="sm"
              aria-label={t(
                missing ? 'kasl.policy.sections.insertOf' : 'kasl.policy.sections.regenerateOf',
                { heading },
              )}
              aria-disabled={busy ? true : undefined}
              onClick={() => {
                if (!busy) setConfirming(section);
              }}
            >
              {t(missing ? 'kasl.policy.sections.insert' : 'kasl.policy.sections.regenerate')}
            </Button>
          </p>
        )}
        {section.state === 'RETIRED' && (
          <p>
            <Button
              size="sm"
              aria-label={t('kasl.policy.sections.removeOf', { heading })}
              aria-disabled={busy ? true : undefined}
              onClick={() => {
                if (!busy) setConfirming(section);
              }}
            >
              {t('kasl.policy.sections.remove')}
            </Button>
          </p>
        )}
        {last === section.heading && <ActionStatus state={status.state} />}
      </div>
    );
  };

  const inserting = confirming?.state === 'MISSING';
  const removing = confirming?.state === 'RETIRED';
  const dialog = (
    <ConfirmDialog
      open={confirming !== null}
      title={t(
        removing
          ? 'kasl.policy.sections.remove'
          : inserting
            ? 'kasl.policy.sections.insert'
            : confirming?.edited === false
              ? 'kasl.policy.sections.confirm.plain.title'
              : 'kasl.policy.sections.confirm.title',
      )}
      danger={removing}
      // 직접 고친 항목은 그 내용이 사라진다고 알린다
      description={
        confirming === null
          ? ''
          : t(
              removing
                ? confirming.edited
                  ? 'kasl.policy.sections.remove.edited.body'
                  : 'kasl.policy.sections.remove.body'
                : inserting
                  ? 'kasl.policy.sections.insert.body'
                  : confirming.edited
                    ? 'kasl.policy.sections.confirm.body'
                    : 'kasl.policy.sections.confirm.plain.body',
              { heading: headingOf(confirming, t) },
            )
      }
      confirmLabel={t(
        removing
          ? 'kasl.policy.sections.remove.action'
          : inserting
            ? 'kasl.policy.sections.insert.action'
            : 'kasl.policy.sections.confirm.action',
      )}
      busy={busy}
      onConfirm={() => {
        if (confirming !== null) change(confirming);
      }}
      onCancel={() => {
        if (!busy) setConfirming(null);
      }}
    >
      {confirming !== null && (
        <PolicyDiffBox
          before={confirming.renderedHtml}
          after={confirming.regeneratedHtml ?? ''}
          caption={t(
            removing ? 'kasl.policy.sections.remove.caption' : 'kasl.policy.sections.diff.caption',
            { heading: headingOf(confirming, t) },
          )}
          {...(removing
            ? {
                afterLabel: t('kasl.policy.sections.remove.after'),
              }
            : {})}
        />
      )}
    </ConfirmDialog>
  );

  const missingHeadings = view.sections
    .filter((section) => section.state === 'MISSING')
    .map((section) => headingOf(section, t));

  return (
    <div className="mb-6 flex flex-col gap-6" data-kasl-policy-sections="">
      {/* 넣을 항목은 긴 목록의 끝에 있을 수 있어 처음에 이름을 알린다 */}
      {(missingHeadings.length > 0 || view.numbersDiffer) && (
        <Notice tone="info">
          <div className="flex flex-col gap-2">
            {missingHeadings.length > 0 && (
              <p>
                {t('kasl.policy.sections.missing.summary', {
                  count: missingHeadings.length,
                  names: missingHeadings.join(', '),
                })}
              </p>
            )}
            {view.numbersDiffer && <p>{t('kasl.policy.sections.numbers')}</p>}
          </div>
        </Notice>
      )}
      {/* 결과를 보일 항목이 목록에 없으면(남은 항목이 없거나 다른 관리자가 먼저 지웠다) 목록 위에 보인다 */}
      {last !== null && !view.sections.some((section) => section.heading === last) && (
        <ActionStatus state={status.state} />
      )}
      <ul ref={listRef} className="flex flex-col gap-3">
        {view.sections.map((section, index) => (
          <li
            key={`${index}-${section.heading}`}
            className="border-line flex flex-col gap-2 border-b pb-3"
            data-kasl-policy-section={section.heading}
          >
            <span tabIndex={-1} className="font-medium wrap-anywhere">
              {headingOf(section, t)}
            </span>
            {tools(section)}
          </li>
        ))}
      </ul>
      {dialog}
    </div>
  );
}
