import { useAiAdminT } from './messages/index.ts';
import { useId, useLayoutEffect, useRef, useState } from 'react';
import { Button } from '../../admin/Button.tsx';
import type { TranslationDraftProps } from '../../admin/extensions.tsx';
import { Notice } from '../../admin/Notice.tsx';
import { originalLines } from '../../admin/translation/TranslationCreatePage.tsx';
import { languageName } from '../../admin/translation/TranslationPanel.tsx';
import { focusByCode } from '../../headless/a11y/focus.tsx';
import { announce } from '../../headless/a11y/live-region.tsx';
import { useLocale } from '../../i18n/react.tsx';
import { type AiTranslationDraft, TRANSLATE_TASK, useAiAdminApi, useAiTask } from './api.ts';
import { AiGeneratedBadge, PersonalDataNote, useAiCall } from './parts.tsx';

/**
 * "번역 만들기"의 AI 번역 초안 (`POST /api/admin/ai/translations/{type}/{id}/draft`).
 *
 * - AI를 쓸 수 없거나 번역 작업(`translate`)을 켜지 않았으면 아무것도 그리지 않는다.
 * - 초안은 제안이다. 사람이 [폼에 넣기]를 눌러야 제목·본문·이미지 설명이 폼에 들어가고, 고친 뒤 저장해야 글이 된다.
 *   넣은 초안으로 저장한 글은 "AI 번역"으로 기록된다(폼이 `aiTranslated: true`로 보낸다).
 * - 번역되지 않은 이미지 설명(`translated: false`)은 원문 그대로다. 몇 개인지 알리고 사람이 직접 쓰게 한다.
 * - 미리보기는 글자로만 보인다(꾸밈은 폼에 넣은 뒤 본문 칸에서 본다).
 */
export function TranslationDraft({ type, id, locale, onUse }: TranslationDraftProps) {
  const t = useAiAdminT();
  const displayLocale = useLocale();
  const api = useAiAdminApi();
  const task = useAiTask(TRANSLATE_TASK);
  const call = useAiCall();
  const headingId = useId();
  const headingRef = useRef<HTMLHeadingElement>(null);
  const resultRef = useRef<HTMLHeadingElement>(null);
  const [draft, setDraft] = useState<AiTranslationDraft | null>(null);
  /** 폼에 넣은 초안에서 번역되지 않은 이미지 설명의 수. 넣은 뒤에도 계속 알린다 */
  const [untranslated, setUntranslated] = useState(0);
  const [arrived, setArrived] = useState(0);

  useLayoutEffect(() => {
    if (arrived > 0 && resultRef.current !== null) focusByCode(resultRef.current);
  }, [arrived]);

  if (task === undefined) return null;
  const language = languageName(locale, displayLocale);

  const request = async () => {
    const value = await call.run((confirmed) => api.translationDraft(type, id, locale, confirmed));
    if (value === null) return;
    setDraft(value);
    setArrived((count) => count + 1);
    announce(t('kasl.ai.translate.ready', { language }));
  };
  const close = (message: string) => {
    setDraft(null);
    announce(message);
    if (headingRef.current !== null) focusByCode(headingRef.current);
  };
  const pending = draft?.images.filter((image) => !image.translated).length ?? 0;

  return (
    <section
      aria-labelledby={headingId}
      className="border-line rounded-card flex flex-col gap-3 border p-4"
      data-kasl-ai-translate=""
    >
      <h2 id={headingId} ref={headingRef} tabIndex={-1} className="text-xl font-bold">
        {t('kasl.ai.translate.title')}
      </h2>
      <p className="text-text-muted">
        {t('kasl.ai.translate.description', { language, use: t('kasl.ai.translate.use') })}
      </p>
      <div>
        <Button
          aria-disabled={call.busy ? true : undefined}
          onClick={() => {
            if (!call.busy) void request();
          }}
        >
          {t('kasl.ai.translate.action', { language })}
        </Button>
      </div>
      <p role="status">{call.waiting ? t('kasl.ai.translate.running') : ''}</p>
      {call.failure !== null && <Notice tone="danger">{call.failure}</Notice>}
      {untranslated > 0 && draft === null && (
        <Notice tone="warning">
          {t('kasl.ai.translate.untranslated', { count: untranslated })}
        </Notice>
      )}
      {draft !== null && (
        <div
          className="border-line-strong rounded-card flex flex-col gap-3 border p-4"
          data-kasl-ai-suggestion="translate"
        >
          <div className="flex flex-wrap items-center gap-2">
            <h3 ref={resultRef} tabIndex={-1} className="text-lg font-bold">
              {t('kasl.ai.translate.suggestion', {
                language: languageName(draft.targetLocale, displayLocale),
              })}
            </h3>
            <AiGeneratedBadge />
          </div>
          <div lang={draft.targetLocale} className="border-line rounded-card border p-3">
            <p className="font-bold">{draft.title}</p>
            {originalLines(draft.bodyHtml).map((line, index) => (
              <p key={`${index}:${line}`}>{line}</p>
            ))}
          </div>
          {draft.glossaryApplied.length > 0 && (
            <p>{t('kasl.ai.translate.glossary', { terms: draft.glossaryApplied.join(', ') })}</p>
          )}
          {draft.keptTerms.length > 0 && (
            <p>{t('kasl.ai.translate.kept', { terms: draft.keptTerms.join(', ') })}</p>
          )}
          {pending > 0 && (
            <Notice tone="warning">
              {t('kasl.ai.translate.untranslated', { count: pending })}
            </Notice>
          )}
          <PersonalDataNote
            masked={draft.maskedPersonalData}
            confirmed={draft.confirmedPersonalData}
          />
          <div className="flex flex-wrap gap-2">
            <Button
              variant="primary"
              onClick={() => {
                onUse({
                  title: draft.title,
                  html: draft.bodyHtml,
                  images: draft.images.map(({ fileId, altState, alt, longDescription }) => ({
                    fileId,
                    altState,
                    alt,
                    longDescription,
                    focalPoint: null,
                  })),
                });
                setUntranslated(pending);
                close(t('kasl.ai.translate.used'));
              }}
            >
              {t('kasl.ai.translate.use')}
            </Button>
            <Button
              onClick={() => {
                close(t('kasl.ai.writing.discarded'));
              }}
            >
              {t('kasl.ai.writing.discard')}
            </Button>
          </div>
        </div>
      )}
      {call.dialog}
    </section>
  );
}
