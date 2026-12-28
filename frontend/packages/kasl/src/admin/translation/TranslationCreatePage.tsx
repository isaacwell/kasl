import { useActionStatus } from '../ActionStatus.tsx';
import { useKaslAdminT } from '../messages/index.ts';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useRef, useState } from 'react';
import { useNavigate, useParams, useSearchParams } from 'react-router';
import { isApiError } from '../../api/errors.ts';
import { apiKey } from '../../api/query.ts';
import { BodyHtml } from '../../site/BodyHtml.tsx';
import { useForm } from '../../headless/form.ts';
import { localize } from '../../i18n/dictionary.ts';
import { useLocale } from '../../i18n/react.tsx';
import { AdminForm, SelectField, TextField } from '../AdminForm.tsx';
import { BodyField, type BodyFieldHandle } from '../content/BodyField.tsx';
import { SaveBar, useLeaveGuard, useSaveFailure } from '../content/edit.tsx';
import { TranslationDraftSlot, useTranslationType } from '../extensions.tsx';
import { Notice, useNotify } from '../Notice.tsx';
import { ErrorState, LoadingState, PageHeader } from '../parts.tsx';
import { languageName } from './TranslationPanel.tsx';
import { useTypeName, useTypeNames } from '../type-names.ts';
import {
  type TranslationOriginal,
  type TranslationOverview,
  translationOriginalUrl,
  translationUrl,
  useTranslationApi,
} from './translation-api.ts';

const BLOCKS = 'p, h1, h2, h3, h4, h5, h6, li, caption, th, td, blockquote';

/**
 * 저장본에서 글자만 꺼내 문단별로 나눈다. AI 번역 초안의 미리보기처럼 저장본만 있는 글을 글자로 보일 때 쓴다:
 * 저장본은 출력본이 아니라 HTML로 넣지 않는다. 참고용 원문은 서버가 준 출력본(`renderedHtml`)으로 그린다.
 */
export function originalLines(html: string): string[] {
  const root = new DOMParser().parseFromString(html, 'text/html').body;
  const lines: string[] = [];
  for (const block of root.querySelectorAll(BLOCKS)) {
    // 다른 블록을 품은 블록(목록을 품은 칸 등)은 안쪽 블록이 따로 나온다
    if (block.querySelector(BLOCKS) !== null) continue;
    const text = block.textContent.replace(/\s+/g, ' ').trim();
    if (text !== '') lines.push(text);
  }
  if (lines.length === 0) {
    const text = root.textContent.replace(/\s+/g, ' ').trim();
    if (text !== '') lines.push(text);
  }
  return lines;
}

/**
 * 번역 만들기 (`/translations/:type/:id/new`).
 *
 * 원문의 제목과 본문을 채운 폼에서 시작한다. 사람이 대상 언어로 고쳐 쓰고 저장하면 같은 번역 묶음에 **임시 글**이 생기고,
 * 그 글의 편집 화면으로 간다(공개는 거기서 따로 한다). 이미지의 대체 텍스트도 언어마다 다시 쓴다(KWCAG 5.1.1).
 * AI 모듈이 있고 번역 작업을 켠 사이트에서는 [AI 번역 초안]이 폼을 채워 준다: 사람이 확인하고 저장해야 글이 된다.
 */
export function TranslationCreatePage() {
  const t = useKaslAdminT();
  const api = useTranslationApi();
  const params = useParams();
  const type = params['type'] ?? '';
  const id = Number(params['id']);
  const overview = useQuery({
    queryKey: apiKey(translationUrl(type, id)),
    queryFn: ({ signal }) => api.overview(type, id, { signal }),
    retry: false,
  });
  const original = useQuery({
    queryKey: apiKey(translationOriginalUrl(type, id)),
    queryFn: ({ signal }) => api.original(type, id, { signal }),
    retry: false,
    // 편집하는 동안 뒤에서 다시 받아 폼을 흔들지 않는다
    staleTime: Infinity,
    gcTime: 0,
  });

  const known = useTranslationType(type);
  const { settled: named } = useTypeNames();

  if (overview.isPending || original.isPending || (known === undefined && !named))
    return <LoadingState />;
  const error = overview.error ?? original.error;
  if (error !== null || overview.data === undefined || original.data === undefined) {
    const denied = isApiError(error, 'forbidden');
    const missing = isApiError(error, 'not-found');
    return (
      <>
        <PageHeader title={t('kasl.translation.new.title')} />
        {denied || missing ? (
          <Notice
            tone="danger"
            title={t(
              denied ? 'kasl.translation.new.forbidden.title' : 'kasl.translation.new.missing',
            )}
          >
            {t(denied ? 'kasl.translation.new.forbidden.body' : 'kasl.translation.new.missingBody')}
          </Notice>
        ) : (
          <ErrorState
            onRetry={() => {
              void overview.refetch();
              void original.refetch();
            }}
          />
        )}
      </>
    );
  }
  return <TranslationForm overview={overview.data} original={original.data} />;
}

interface Values {
  locale: string;
  title: string;
}

interface TranslationFormProps {
  overview: TranslationOverview;
  original: TranslationOriginal;
}

function TranslationForm({ overview, original }: TranslationFormProps) {
  const t = useKaslAdminT();
  const locale = useLocale();
  const typeName = useTypeName();
  const api = useTranslationApi();
  const navigate = useNavigate();
  const notify = useNotify();
  const queryClient = useQueryClient();
  const [searchParams] = useSearchParams();
  const known = useTranslationType(overview.type);
  const body = useRef<BodyFieldHandle>(null);
  const [dirty, setDirty] = useState(false);
  /** AI 번역 초안을 폼에 넣었는지. 참이면 저장할 때 "AI 번역"으로 기록한다 */
  const [aiTranslated, setAiTranslated] = useState(false);
  /** 저장 버튼 아래 상태 줄. 저장하면 새 글의 편집 화면으로 가므로 여기에는 저장하지 못한 이유만 보인다 */
  const status = useActionStatus();
  const failure = useSaveFailure<Values>({ status, body, fields: ['locale', 'title'] });
  const leave = useLeaveGuard(dirty);
  const back = known?.editPath(original.id) ?? '/';

  const missing = overview.locales.filter((slot) => slot.entry === null);
  const preset = searchParams.get('locale') ?? '';
  const form = useForm<Values>({
    initialValues: {
      locale: missing.some((slot) => slot.locale === preset) ? preset : (missing[0]?.locale ?? ''),
      title: original.title,
    },
    validate: (values) => ({
      ...(values.locale === '' ? { locale: t('kasl.translation.new.error.locale') } : {}),
      ...(values.title.trim() === '' ? { title: t('kasl.translation.new.error.title') } : {}),
    }),
    onSubmit: (values) =>
      failure.run(async () => {
        const request = body.current?.read();
        if (request === null || request === undefined) {
          status.failAtField();
          return;
        }
        const created = await api.createDraft(overview.type, original.id, {
          locale: values.locale,
          title: values.title.trim(),
          body: request,
          ...(aiTranslated ? { aiTranslated: true } : {}),
        });
        // 원문의 "언어판" 구역이 새 글을 보이게 한다
        await queryClient.invalidateQueries({
          queryKey: apiKey(translationUrl(overview.type, original.id)),
        });
        leave.allowNext();
        notify(
          t('kasl.translation.new.created', { language: languageName(created.locale, locale) }),
          { keepOnNavigate: true },
        );
        void navigate(known?.editPath(created.id) ?? '/');
      }),
  });
  const target = form.field('locale');
  const title = form.field('title');
  const edited =
    <Value,>(onChange: (value: Value) => void) =>
    (value: Value) => {
      onChange(value);
      setDirty(true);
    };

  const heading = (
    <PageHeader
      title={t('kasl.translation.new.title')}
      description={t('kasl.translation.new.description', {
        kind: known === undefined ? typeName(overview.type) : localize(known.label, locale),
        language: languageName(original.locale, locale),
      })}
    />
  );
  if (!overview.translatable || missing.length === 0) {
    return (
      <>
        {heading}
        <Notice
          tone="info"
          title={t(
            overview.translatable
              ? 'kasl.translation.new.complete.title'
              : 'kasl.translation.new.forbidden.title',
          )}
        >
          {t(
            overview.translatable
              ? 'kasl.translation.new.complete.body'
              : 'kasl.translation.new.forbidden.body',
          )}
        </Notice>
      </>
    );
  }

  return (
    <>
      {heading}
      <div className="flex flex-col gap-6">
        <details className="border-line rounded-card border p-4" data-kasl-original="">
          <summary className="cursor-pointer font-bold">
            {t('kasl.translation.new.original', {
              language: languageName(original.locale, locale),
            })}
          </summary>
          <div lang={original.locale} className="mt-3 flex flex-col gap-2">
            <p className="text-lg font-bold">{original.title}</p>
            {/* 서버가 정화해 그린 출력본이다(관리자 미리보기와 같다): 저장본을 HTML로 넣지 않는다 */}
            <BodyHtml html={original.renderedHtml} className="max-w-prose" />
          </div>
        </details>
        {target.value !== '' && (
          <TranslationDraftSlot
            type={overview.type}
            id={original.id}
            locale={target.value}
            onUse={(suggestion) => {
              title.onChange(suggestion.title);
              body.current?.replace({ html: suggestion.html, images: suggestion.images });
              setAiTranslated(true);
              setDirty(true);
            }}
          />
        )}
        {aiTranslated && <Notice tone="info">{t('kasl.translation.new.aiApplied')}</Notice>}
        <AdminForm onSubmit={form.handleSubmit}>
          <SelectField
            label={t('kasl.translation.new.field.locale')}
            help={t('kasl.translation.new.field.locale.help')}
            required
            value={target.value}
            onChange={edited(target.onChange)}
            error={target.error}
            inputRef={target.inputRef}
            options={missing.map((slot) => ({
              value: slot.locale,
              label: languageName(slot.locale, locale),
            }))}
          />
          <TextField
            label={t('kasl.translation.new.field.title')}
            width="wide"
            autoComplete="off"
            required
            maxLength={200}
            lang={target.value}
            value={title.value}
            onChange={edited(title.onChange)}
            error={title.error}
            inputRef={title.inputRef}
          />
          <BodyField
            label={t('kasl.translation.new.field.body')}
            help={t('kasl.translation.new.field.body.help')}
            required
            initialValue={{ html: original.bodyHtml, images: original.images }}
            handleRef={body}
            error={failure.bodyError}
            draftTitle={title.value}
            onRestoreTitle={edited(title.onChange)}
            onChange={() => {
              setDirty(true);
            }}
          />
          <SaveBar
            status={status.state}
            saving={form.submitting}
            cancelTo={back}
            back="original"
            saveLabel={t('kasl.translation.new.save')}
          />
        </AdminForm>
      </div>
      {leave.dialog}
    </>
  );
}
