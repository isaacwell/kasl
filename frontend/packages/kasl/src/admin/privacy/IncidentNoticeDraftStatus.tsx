import type { ReactNode } from 'react';
import { formatDateTime } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { useKaslAdminT } from '../messages/index.ts';
import { Notice } from '../Notice.tsx';
import { languageName } from '../translation/TranslationPanel.tsx';
import { kindCode } from './IncidentNoticeQuestions.tsx';
import {
  type IncidentGroup,
  type NoticeDraft,
  type NoticeDraftView,
  SUBJECT_BLOCK,
  VARIANT_ALL,
  VARIANT_POSTING,
} from './incidents-api.ts';

/*
 * 사고 상세, 메일 경로 화면, 직접 알림의 기록이 함께 읽는 통지문의 상태: 종류와 마지막 수정, 빠진 법정 항목, 메일을 보낼 수 없는 이유.
 */

/** 통지문 한 줄: "유출 통지 · 홍길동이(가) 2026. 3. 2. 10:00에 수정" */
export function DraftStatusLine({ draft }: { draft: NoticeDraft }) {
  const t = useKaslAdminT();
  const locale = useLocale();
  return (
    <>
      {t('kasl.privacyIncidents.draft.status', {
        kind: t(`kasl.privacyIncidents.draft.kind.${kindCode(draft.kind, draft.purpose)}`),
        name: draft.updatedByName,
        at: formatDateTime(draft.updatedAt, locale),
      })}
    </>
  );
}

/** 항목의 이름(통지문의 고정 제목). 통지문의 언어가 아니라 관리자가 보는 화면의 언어로, 없으면 사이트의 기본 언어로 적는다 */
export const screenHeadings = (
  view: Pick<NoticeDraftView, 'headings' | 'locales'>,
  locale: string,
): Readonly<Record<string, string>> =>
  view.headings[locale] ??
  view.headings[view.locales.find((item) => item.isDefault)?.tag ?? ''] ??
  {};

/** 이메일 통지문에 빠진 법정 항목의 이름. 통지문이 여러 벌이거나 여러 언어면 어느 것에 빠졌는지 함께 적는다 */
export function useMissingNames(): (view: NoticeDraftView) => string[] {
  const t = useKaslAdminT();
  const locale = useLocale();
  return (view) => {
    const headings = screenHeadings(view, locale);
    const { texts, languages } = view.draft ?? { texts: {}, languages: {} };
    const severalLanguages = Object.values(languages).includes('WRITE');
    const severalGroups = !(VARIANT_ALL in texts);
    return view.missing
      .filter((found) => found.variant !== VARIANT_POSTING)
      .flatMap((found) =>
        found.blocks
          .filter((block) => block !== SUBJECT_BLOCK)
          .map((block) => {
            const item = (headings[block] ?? block).replace(/^■\s*/, '');
            const where = [
              ...(severalGroups
                ? [t(`kasl.privacyIncidents.group.${found.variant as IncidentGroup}`)]
                : []),
              ...(severalLanguages
                ? [
                    t('kasl.privacyIncidents.draft.missing.language', {
                      language: languageName(found.locale, locale),
                    }),
                  ]
                : []),
            ];
            return where.length === 0
              ? item
              : t('kasl.privacyIncidents.draft.missing.where', { item, where: where.join(', ') });
          }),
      );
  };
}

/** 메일을 보낼 수 없는 이유를 글로. `problems`는 서버가 준 이름이다 */
export function useProblemTexts(): (
  view: NoticeDraftView,
  problems?: readonly string[],
) => string[] {
  const t = useKaslAdminT();
  const locale = useLocale();
  return (view, problems = view.problems) => {
    const { draft } = view;
    if (draft === null) return [t('kasl.privacyIncidents.draft.send.blocked.none')];
    return problems.flatMap((problem) => {
      switch (problem) {
        case 'kind':
          return [t('kasl.privacyIncidents.draft.problem.kind')];
        case 'type':
          return [t('kasl.privacyIncidents.draft.problem.type')];
        case 'missing':
          return [t('kasl.privacyIncidents.draft.send.blocked.missing')];
        case 'language':
          return view.locales
            .filter((item) => !item.isDefault && !(item.tag in draft.languages))
            .map((item) =>
              t('kasl.privacyIncidents.draft.problem.language', {
                language: languageName(item.tag, locale),
              }),
            );
        case 'groups':
          return [t('kasl.privacyIncidents.draft.problem.groups')];
        case 'sensitive':
          return [t('kasl.privacyIncidents.draft.q1.sensitiveMismatch')];
        default:
          return [t('kasl.privacyIncidents.draft.problem.group')];
      }
    });
  };
}

/** 보낼 수 없는 이유의 상자. 없으면 그리지 않는다. 버튼이 `id`를 `aria-describedby`로 가리킨다 */
export function BlockedNotice({
  id,
  reasons,
  actions,
}: {
  id: string;
  reasons: readonly string[];
  actions?: ReactNode;
}) {
  if (reasons.length === 0) return null;
  return (
    <div id={id} data-kasl-draft-blocked="">
      <Notice tone="warning" {...(actions === undefined ? {} : { actions })}>
        {reasons.join(' ')}
      </Notice>
    </div>
  );
}
