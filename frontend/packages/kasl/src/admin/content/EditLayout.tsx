import { useKaslAdminT } from '../messages/index.ts';
import { type ReactNode, useId } from 'react';
import { formatDateTime } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { formColumnClass } from '../../ui/form.tsx';
import { Status } from '../StatusBadge.tsx';
import { toKnownStatus } from './list.tsx';
import type { PublishStatus } from './types.ts';

export interface EditLayoutProps {
  /** 본문 단: 맨 위에 글을 올릴 곳과 언어(게시판·분류, 새 글의 언어), 그 아래 제목, 본문, 첨부 */
  main: ReactNode;
  /** 게시 설정 단: 공개 상태(`PublishPanel`), 고정·태그 같은 게시 칸, 댓글 상태(`PostCommentStatusSlot`) */
  aside: ReactNode;
  /** 게시 설정 단의 제목(h2). 기본 "게시 설정" */
  asideTitle?: string;
  /** 폼 끝의 저장 줄(`SaveBar`). 두 단 모두의 칸 뒤에 온다(제출 버튼은 입력 칸 뒤, KWCAG 5.3.2) */
  footer: ReactNode;
}

/**
 * 글 편집 화면의 배치. `AdminForm wide` 안에 둔다.
 *
 * - 이 틀이 놓인 자리(관리자 본문 영역)의 폭이 64rem 이상이면 두 단이다: 왼쪽 본문 단, 오른쪽 게시 설정 단(17~22rem).
 *   본문 단은 본문 편집기가 있으면 남은 너비를 모두 쓴다. 편집기와 제목(`width="wide"`)이 그 너비이고 나머지 칸은 48rem까지다.
 *   뷰포트가 아니라 자리의 폭을 본다(container query): 곁 패널을 열거나 메뉴가 넓어도 맞게 바뀐다.
 * - 좁으면 한 단이고 게시 설정 단은 본문 단 아래, 저장 줄 위에 온다.
 * - 코드 순서(= 읽는 순서, 탭 순서)는 화면 폭과 관계없이 본문 단 → 게시 설정 단 → 저장 줄이다. 넓은 화면에서 저장 줄은
 *   본문 단 바로 아래에 보인다.
 * - 고정(sticky) 단·고정 저장 막대는 쓰지 않는다: 확대한 화면에서 내용을 가린다. 편집기의 도구 모음도 고정하지 않고, 편집기 틀이
 *   창보다 높아지지 않게 해 늘 보이게 한다(`editor.css`의 `kasl-editor-frame`).
 */
export function EditLayout({ main, aside, asideTitle, footer }: EditLayoutProps) {
  const t = useKaslAdminT();
  const headingId = useId();
  return (
    <div className="@container" data-kasl-edit-layout="">
      <div className="@5xl:edit-layout-cols grid items-start gap-x-8 gap-y-7">
        <div
          className={`flex min-w-0 flex-col gap-7 @5xl:col-start-1 @5xl:row-start-1 ${formColumnClass}`}
          data-kasl-edit-main=""
        >
          {main}
        </div>
        <section
          aria-labelledby={headingId}
          className="border-line rounded-card flex min-w-0 flex-col gap-6 border p-4 @5xl:col-start-2 @5xl:row-span-2 @5xl:row-start-1"
          data-kasl-edit-aside=""
        >
          <h2 id={headingId} className="text-lg font-bold">
            {asideTitle ?? t('kasl.content.layout.aside')}
          </h2>
          {aside}
        </section>
        <div className="min-w-0 @5xl:col-start-1 @5xl:row-start-2">{footer}</div>
      </div>
    </div>
  );
}

export interface EditSummaryProps {
  /** 지금 공개 상태. 새 글(아직 저장하지 않음)이면 주지 않는다 */
  status?: PublishStatus | undefined;
  /** 예약 시각(예약 상태일 때 상태 옆에 적는다) */
  scheduledAt?: string | null | undefined;
  /** 글의 언어 이름(예: "한국어"). 언어가 하나뿐인 사이트와, 선택 칸이 언어를 보이는 새 글은 주지 않는다 */
  language?: string | undefined;
  /** 마지막 저장 시각(서버의 `updatedAt`). 새 글이면 주지 않는다 */
  savedAt?: string | null | undefined;
  /** 그 밖에 한 줄에 더할 것(이름과 값) */
  extra?: readonly { label: string; value: ReactNode }[];
}

/**
 * 편집 화면 맨 위의 요약 줄: 상태 · 언어 · 마지막 저장 시각을 한 줄에. 좁으면 줄을 바꾼다.
 * 이름과 값의 목록(`<dl>`)이라 화면 낭독기가 "상태 임시"처럼 짝지어 읽는다. 상태는 글자와 아이콘으로 보인다(색만이 아니다).
 * 저장·상태 변경 뒤에는 화면의 글이 바뀌어 저절로 새 값을 보인다(알리지는 않는다: 결과는 상태 줄과 알림 영역이 알린다).
 */
export function EditSummary({ status, scheduledAt, language, savedAt, extra }: EditSummaryProps) {
  const t = useKaslAdminT();
  const locale = useLocale();
  const items: { label: string; value: ReactNode }[] = [
    {
      label: t('kasl.content.summary.status'),
      value:
        status === undefined ? (
          t('kasl.content.summary.new')
        ) : (
          <span className="inline-flex flex-wrap items-center gap-x-2">
            <Status status={toKnownStatus(status)} />
            {status === 'SCHEDULED' && scheduledAt !== null && scheduledAt !== undefined && (
              <span>
                {t('kasl.content.publish.scheduledAt', { at: formatDateTime(scheduledAt, locale) })}
              </span>
            )}
          </span>
        ),
    },
  ];
  if (language !== undefined) {
    items.push({ label: t('kasl.content.summary.language'), value: language });
  }
  if (savedAt !== undefined && savedAt !== null) {
    items.push({
      label: t('kasl.content.summary.savedAt'),
      value: formatDateTime(savedAt, locale),
    });
  }
  items.push(...(extra ?? []));
  return (
    <dl
      className="bg-surface-raised rounded-card flex flex-wrap items-center gap-x-6 gap-y-1 px-4 py-2"
      data-kasl-edit-summary=""
    >
      {items.map((item) => (
        <div key={item.label} className="flex flex-wrap items-center gap-x-2">
          <dt className="text-text-muted">{item.label}</dt>
          <dd>{item.value}</dd>
        </div>
      ))}
    </dl>
  );
}
