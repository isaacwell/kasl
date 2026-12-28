import { useKaslAdminT } from '../messages/index.ts';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useEffect, useId, useRef } from 'react';
import { isApiError } from '../../api/errors.ts';
import { apiKey } from '../../api/query.ts';
import { useLocale } from '../../i18n/react.tsx';
import { LinkButton, TextLink } from '../Button.tsx';
import { toKnownStatus } from '../content/list.tsx';
import { useTranslationType } from '../extensions.tsx';
import { Notice } from '../Notice.tsx';
import { Status } from '../StatusBadge.tsx';
import { AiAssistBadge } from './AiAssistBadge.tsx';
import { translationNewPath, translationUrl, useTranslationApi } from './translation-api.ts';

/** 언어 태그(`en`)를 화면의 언어로 적은 이름("영어")으로 바꾼다 */
export function languageName(tag: string, displayLocale: string): string {
  try {
    return new Intl.DisplayNames([displayLocale], { type: 'language' }).of(tag) ?? tag;
  } catch {
    return tag;
  }
}

export interface TranslationPanelProps {
  /** 서버의 종류 이름 (번역 만들기를 붙인 콘텐츠 종류의 이름). 예: `board-post` */
  type: string;
  /** 지금 편집하는 글 */
  id: number;
  /**
   * 지금 편집하는 글의 버전. 저장·공개·숨김으로 바뀌면 언어판 목록을 다시 불러와 이 글 줄의 상태를 맞춘다(공개했는데 "임시"로 남지 않게).
   * 빠뜨리면 컴파일 오류가 나도록 꼭 받는다
   */
  version: number;
}

/**
 * 편집 화면의 "언어판" 구역 (같은 묶음의 번역 목록과 "번역 만들기").
 *
 * 사이트가 켠 언어마다 한 줄씩, 그 언어판이 있는지와 공개 상태를 글자로 보인다. 지금 보는 글의 줄에는 "이 글"이라고 적고,
 * 번역이 있는 묶음에서는 번역이 시작된 글의 줄에 "원문"이라고 적는다.
 * 휴지통에 있는 언어판은 "휴지통에 있음"이라고 적는다. 원문이 휴지통에 있으면 남은 번역 글에 "원문"을 붙이지 않는다.
 * 없는 언어에는 [번역 만들기]가 있다(만들 권한이 있을 때). 만든 글은 늘 임시이고 공개는 따로 한다.
 *
 * 번역 글에 원문과 글자가 똑같은 부분(제목, 본문, 이미지 설명)이 있으면 번역했는지 확인하라고 알린다. 저장된 글로 서버가 판정하고,
 * 고유한 이름처럼 같은 것이 맞을 수도 있어 공개를 막지 않는다.
 *
 * 언어가 하나뿐인 사이트, 번역 만들기를 지원하지 않는 종류(404), 볼 권한이 없을 때(403)는 아무것도 그리지 않는다.
 * 지원하는 종류가 있는지 미리 묻지 않으므로 지원하는 종류의 편집 화면에만 둔다.
 */
export function TranslationPanel({ type, id, version }: TranslationPanelProps) {
  const t = useKaslAdminT();
  const locale = useLocale();
  const api = useTranslationApi();
  const known = useTranslationType(type);
  const headingId = useId();
  const overview = useQuery({
    queryKey: apiKey(translationUrl(type, id)),
    queryFn: ({ signal }) => api.overview(type, id, { signal }),
    // 없는 종류와 권한 없음은 다시 불러도 같다
    retry: false,
  });
  const queryClient = useQueryClient();
  const seenVersion = useRef(version);
  useEffect(() => {
    if (seenVersion.current === version) return;
    seenVersion.current = version;
    void queryClient.invalidateQueries({ queryKey: apiKey(translationUrl(type, id)) });
  }, [queryClient, type, id, version]);

  if (overview.isPending) return null;
  if (overview.isError) {
    if (isApiError(overview.error, 'not-found') || isApiError(overview.error, 'forbidden')) {
      return null;
    }
    return (
      <section aria-labelledby={headingId} className="border-line rounded-card border p-4">
        <h2 id={headingId} className="text-xl font-bold">
          {t('kasl.translation.panel.title')}
        </h2>
        <p role="alert" className="mt-2">
          {t('kasl.translation.panel.failed')}
        </p>
      </section>
    );
  }
  const { locales, translatable, sameAsOriginal } = overview.data;
  if (locales.length < 2) return null;

  return (
    <section
      aria-labelledby={headingId}
      className="border-line rounded-card flex flex-col gap-3 border p-4"
      data-kasl-translations=""
    >
      <h2 id={headingId} className="text-xl font-bold">
        {t('kasl.translation.panel.title')}
      </h2>
      <p className="text-text-muted">{t('kasl.translation.panel.description')}</p>
      {sameAsOriginal.length > 0 && (
        <Notice tone="warning">
          {t('kasl.translation.panel.sameAsOriginal', {
            parts: sameAsOriginal
              .map((part) => t(`kasl.translation.panel.part.${part}`))
              .join(', '),
          })}
        </Notice>
      )}
      <ul className="divide-line border-line flex flex-col divide-y border-y">
        {locales.map((slot) => {
          const language = languageName(slot.locale, locale);
          const entry = slot.entry;
          return (
            <li
              key={slot.locale}
              className="flex flex-wrap items-center gap-x-3 gap-y-1 py-2"
              data-locale={slot.locale}
            >
              <strong className="min-w-24">{language}</strong>
              {entry === null ? (
                <>
                  <span className="text-text-muted">
                    {t(
                      slot.trashed
                        ? 'kasl.translation.panel.trashed'
                        : 'kasl.translation.panel.missing',
                    )}
                  </span>
                  {translatable && (
                    <LinkButton
                      size="sm"
                      className="ms-auto"
                      to={translationNewPath(type, id, slot.locale)}
                    >
                      {t('kasl.translation.panel.create', { language })}
                    </LinkButton>
                  )}
                </>
              ) : (
                <>
                  {slot.source || known === undefined ? (
                    <span lang={entry.locale}>{entry.title}</span>
                  ) : (
                    <TextLink to={known.editPath(entry.id)} lang={entry.locale}>
                      {entry.title}
                    </TextLink>
                  )}
                  {slot.source && <span>{t('kasl.translation.panel.current')}</span>}
                  {/* 번역이 하나라도 있을 때만 어느 글이 원문인지 적는다 */}
                  {slot.original && overview.data.groupId !== null && (
                    <span data-kasl-original-mark="">{t('kasl.translation.panel.original')}</span>
                  )}
                  <Status status={toKnownStatus(entry.status)} />
                  <AiAssistBadge value={entry.aiAssist} />
                </>
              )}
            </li>
          );
        })}
      </ul>
      {locales.some((slot) => slot.trashed) && (
        <p className="text-text-muted">{t('kasl.translation.panel.trashed.help')}</p>
      )}
    </section>
  );
}
