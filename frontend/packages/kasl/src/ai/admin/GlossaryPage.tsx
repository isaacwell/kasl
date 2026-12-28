import { ADMIN_MAIN_ID } from '../../admin/AdminLayout.tsx';
import { useAiAdminT } from './messages/index.ts';
import { useLanguageName } from '../../admin/type-names.ts';
import { type UseQueryResult, useQuery, useQueryClient } from '@tanstack/react-query';
import { type Ref, type SyntheticEvent, useId, useLayoutEffect, useRef, useState } from 'react';
import {
  ActionStatus,
  type ActionStatusControl,
  useActionStatus,
} from '../../admin/ActionStatus.tsx';
import { AdminForm, TextAreaField, useFormGuard } from '../../admin/AdminForm.tsx';
import { Button } from '../../admin/Button.tsx';
import { ConflictNotice, useReloadLatest } from '../../admin/content/edit.tsx';
import { useHeldForms } from '../../admin/held-forms.ts';
import { Notice } from '../../admin/Notice.tsx';
import { ErrorState, LoadingState, PageHeader } from '../../admin/parts.tsx';
import { isApiError, isConflict, isSessionEnded } from '../../api/errors.ts';
import { apiKey, isLoadFailed } from '../../api/query.ts';
import { focusByCode, useRemountFocus, useRemovedItemFocus } from '../../headless/a11y/focus.tsx';
import { announce } from '../../headless/a11y/live-region.tsx';
import { useField } from '../../headless/form.ts';
import { FieldError, controlClass, labelClass } from '../../ui/form.tsx';
import { describeAiError } from '../errors.ts';
import { AI_GLOSSARY_URL, type AiGlossary, useAiAdminApi } from './api.ts';

/** 화면의 낱말 쌍 한 줄. `key`는 줄을 지우고 더해도 칸이 섞이지 않게 붙이는 화면의 번호다 */
interface Row {
  key: number;
  term: string;
  translations: Record<string, string>;
}

/**
 * AI 번역 용어집 (`/ai/glossary`, 용어집 메뉴). 번역 초안을 만들 때 원문에 나오는 말만 그 언어의 번역으로 공급자에게 보내고,
 * 번역하지 않을 말은 가명 기호로 바꿔 보낸 뒤 되돌린다.
 *
 * - 낱말 쌍은 표다(원문 | 언어별 번역 | 삭제). 좁은 화면(768px 미만)에서는 행이 카드로 바뀌고 칸마다 이름이 보인다.
 *   [행 추가]·[n번 행 삭제]로 고치고, [원문의 말 가나다순으로 정렬]로 늘어놓는다.
 * - 저장 전에 화면이 원문이 빈 행, 같은 원문의 말, 번역이 하나도 없는 행을 찾아 그 칸에 알린다. 서버가 거부한 칸
 *   (`terms[2].term`, `terms[2].translations[en]`, `keep[0]`)도 그 칸에 잇는다.
 * - 번역하지 않을 말은 한 줄에 하나씩 적는다.
 * - 고칠 권한(용어집 메뉴의 UPDATE)이 없으면 보기만 한다. 저장하면 설정 저장소에 남고 바꾼 기록이 감사 로그에 남는다.
 *   처음 값은 설정 파일(`kasl.ai.translation`)이다. 그 사이에 다른 사람이 고쳤으면(409) 알리고 쓰던 줄은 그대로 둔다.
 */
export function GlossaryPage() {
  const t = useAiAdminT();
  const api = useAiAdminApi();
  // 상태 줄은 폼 밖(페이지)에 둔다: 저장하면 폼이 새 버전으로 다시 그려지는데, 새로 생긴 상태 줄의 글은 읽히지 않는다
  const status = useActionStatus();
  const glossary = useQuery({
    queryKey: apiKey(AI_GLOSSARY_URL),
    queryFn: ({ signal }) => api.glossary({ signal }),
    retry: false,
  });
  // 저장하면 폼이 새 버전으로 다시 그려진다: 초점은 새 폼의 같은 버튼으로 간다
  const formRef = useRemountFocus<HTMLDivElement>(glossary.data?.version, ADMIN_MAIN_ID);
  const header = (
    <PageHeader
      title={t('kasl.ai.glossary.title')}
      description={t('kasl.ai.glossary.description')}
    />
  );
  if (glossary.isPending) return <LoadingState />;
  if (isLoadFailed(glossary)) {
    return (
      <>
        {header}
        <ErrorState onRetry={() => void glossary.refetch()} />
      </>
    );
  }
  return (
    <>
      {header}
      <div ref={formRef} className="contents">
        <GlossaryEditor glossary={glossary.data} query={glossary} status={status} />
      </div>
      {glossary.data.canUpdate && <ActionStatus state={status.state} className="mt-2" />}
    </>
  );
}

function toRows(glossary: AiGlossary): Row[] {
  return glossary.terms.map((term, index) => ({
    key: index + 1,
    term: term.term,
    translations: { ...term.translations },
  }));
}

/** 칸 하나의 오류 자리: 원문 칸은 `<행 key>:term`, 번역 칸은 `<행 key>:<언어>`, 번역하지 않을 말은 `keep` */
type ErrorMap = Record<string, string>;

const filled = (row: Row) =>
  row.term.trim() !== '' || Object.values(row.translations).some((value) => value.trim() !== '');

/** 저장 전 화면 검사. 빈 행(원문도 번역도 없는 행)은 저장하지 않으므로 넘긴다 */
function checkGlossaryRows(
  rows: readonly Row[],
  locales: readonly string[],
  messages: { termRequired: string; duplicate: string; noTranslation: string },
): ErrorMap {
  const errors: ErrorMap = {};
  const seen = new Set<string>();
  for (const row of rows) {
    if (!filled(row)) continue;
    const term = row.term.trim();
    if (term === '') {
      errors[`${row.key}:term`] = messages.termRequired;
    } else if (seen.has(term.toLowerCase())) {
      errors[`${row.key}:term`] = messages.duplicate;
    } else {
      seen.add(term.toLowerCase());
    }
    const first = locales[0];
    if (
      first !== undefined &&
      locales.every((locale) => (row.translations[locale] ?? '').trim() === '')
    ) {
      errors[`${row.key}:${first}`] = messages.noTranslation;
    }
  }
  return errors;
}

/** 서버의 칸 이름(`terms[2].term`, `terms[2].translations[en]`, `keep[0]`)을 화면의 칸으로 바꾼다 */
function errorSlot(field: string, sent: readonly Row[]): string | null {
  const term = /^terms\[(\d+)\]\.term$/.exec(field);
  if (term !== null) return `${sent[Number(term[1])]?.key ?? -1}:term`;
  const translation = /^terms\[(\d+)\]\.translations\[([^\]]+)\]$/.exec(field);
  if (translation !== null) return `${sent[Number(translation[1])]?.key ?? -1}:${translation[2]}`;
  return field === 'keep' || field.startsWith('keep[') ? 'keep' : null;
}

interface CellFieldProps {
  label: string;
  value: string;
  error: string | undefined;
  readOnly: boolean;
  lang?: string;
  inputRef?: Ref<HTMLInputElement>;
  setRef: (element: HTMLInputElement | null) => void;
  onChange: (value: string) => void;
}

/**
 * 표의 칸 하나. 넓은 화면에서는 열 제목이 보이므로 칸 이름("2번 원문의 말")은 화면 낭독기에만 읽히고, 좁은 화면의 카드에서는
 * 칸 위에 보인다. 오류는 칸 아래에 글로 보이고 칸에 연결된다
 */
function CellField({
  label,
  value,
  error,
  readOnly,
  lang,
  inputRef,
  setRef,
  onChange,
}: CellFieldProps) {
  const field = useField({ error, hasHelp: false });
  return (
    <div className="flex flex-col gap-1.5">
      <label {...field.labelProps} className={`${labelClass} md:sr-only`}>
        {label}
      </label>
      <input
        {...field.controlProps}
        ref={(element) => {
          setRef(element);
          if (typeof inputRef === 'function') inputRef(element);
          else if (inputRef !== undefined && inputRef !== null) {
            Object.assign(inputRef, { current: element });
          }
        }}
        className={controlClass}
        autoComplete="off"
        maxLength={100}
        readOnly={readOnly}
        value={value}
        {...(lang === undefined ? {} : { lang })}
        onChange={(event) => {
          onChange(event.target.value);
        }}
      />
      {error !== undefined && <FieldError id={field.errorProps.id}>{error}</FieldError>}
    </div>
  );
}

const HEAD =
  'border-line text-text-muted bg-surface-raised border-b px-3 py-2.5 text-start text-sm font-semibold';
const CELL = 'px-3 py-2 align-top max-md:block max-md:px-0';

/** 고치는 동안 폼의 바탕을 붙들어 둔다(`useHeldForms`): 다른 관리자가 먼저 고쳐도 쓰던 줄을 지우지 않는다 */
function GlossaryEditor({
  glossary,
  query,
  status,
}: {
  glossary: AiGlossary;
  query: UseQueryResult<AiGlossary>;
  status: ActionStatusControl;
}) {
  const forms = useHeldForms(glossary, (each) => each.version);
  const reloadLatest = useReloadLatest();
  const form = forms.form('edit');
  return (
    <>
      {forms.stale && (
        <div className="mb-4">
          <ConflictNotice
            onReload={() => {
              reloadLatest(query, () => {
                forms.discard();
                status.reset();
              });
            }}
          />
        </div>
      )}
      <GlossaryForm
        key={form.key}
        glossary={form.data}
        status={status}
        onEdit={form.edit}
        onSaved={(saved) => {
          forms.done(form.data, saved, 'edit');
        }}
        onConflict={() => forms.conflict(() => query.refetch())}
      />
    </>
  );
}

function GlossaryForm({
  glossary,
  status,
  onEdit,
  onSaved,
  onConflict,
}: {
  glossary: AiGlossary;
  onEdit: () => void;
  onSaved: (saved: AiGlossary) => void;
  onConflict: () => Promise<unknown>;
  /** 페이지가 쥔 상태 줄 */
  status: ActionStatusControl;
}) {
  const t = useAiAdminT();
  const languageName = useLanguageName();
  const api = useAiAdminApi();
  const queryClient = useQueryClient();
  const termsId = useId();
  const nextKey = useRef(glossary.terms.length + 1);
  const firstNewRef = useRef<HTMLInputElement>(null);
  const cells = useRef(new Map<string, HTMLElement>());
  const keepRef = useRef<HTMLTextAreaElement>(null);
  const [rows, setRows] = useState<Row[]>(() => toRows(glossary));
  const [keep, setKeep] = useState(glossary.keep.join('\n'));
  const [saving, setSaving] = useState(false);
  const [errors, setErrors] = useState<ErrorMap>({});
  const { listRef, fallbackRef, focusNext } = useRemovedItemFocus<HTMLTableSectionElement>();
  /** 줄을 더했으면 그 줄의 첫 칸으로 초점을 옮긴다 */
  const [added, setAdded] = useState(0);
  const readOnly = !glossary.canUpdate;
  const markEdited = () => {
    status.markDirty();
    onEdit();
  };

  useLayoutEffect(() => {
    if (added > 0 && firstNewRef.current !== null) focusByCode(firstNewRef.current);
  }, [added]);

  const change = (key: number, slot: string, update: (row: Row) => Row) => {
    markEdited();
    setRows((current) => current.map((row) => (row.key === key ? update(row) : row)));
    setErrors((current) => {
      if (current[slot] === undefined) return current;
      return Object.fromEntries(Object.entries(current).filter(([each]) => each !== slot));
    });
  };

  const cellRef = (slot: string) => (element: HTMLElement | null) => {
    if (element === null) cells.current.delete(slot);
    else cells.current.set(slot, element);
  };

  /** 오류를 칸에 보이고 첫 오류 칸(표의 순서)으로 초점을 옮긴다 */
  const showErrors = (next: ErrorMap) => {
    setErrors(next);
    const order = [
      ...rows.flatMap((row) => [
        `${row.key}:term`,
        ...glossary.locales.map((locale) => `${row.key}:${locale}`),
      ]),
      'keep',
    ];
    const first = order.find((slot) => next[slot] !== undefined);
    if (first === undefined) return;
    announce(next[first] ?? '', 'assertive');
    const target = first === 'keep' ? keepRef.current : cells.current.get(first);
    if (target !== null && target !== undefined) focusByCode(target);
  };

  const guard = useFormGuard();
  const submit = async (event: SyntheticEvent) => {
    event.preventDefault();
    if (readOnly || saving) return;
    const found = checkGlossaryRows(rows, glossary.locales, {
      termRequired: t('kasl.ai.glossary.error.termRequired'),
      duplicate: t('kasl.ai.glossary.error.duplicate'),
      noTranslation: t('kasl.ai.glossary.error.noTranslation'),
    });
    if (Object.keys(found).length > 0) {
      showErrors(found);
      return;
    }
    const sent = rows.filter(filled);
    setSaving(true);
    setErrors({});
    status.start();
    try {
      const saved = await api.updateGlossary(
        sent.map((row) => ({ term: row.term.trim(), translations: row.translations })),
        keep
          .split('\n')
          .map((word) => word.trim())
          .filter((word) => word !== ''),
        glossary.version,
      );
      onSaved(saved);
      guard.saved();
      queryClient.setQueryData(apiKey(AI_GLOSSARY_URL), saved);
      status.succeed((time) => t('kasl.ai.glossary.saved', { time }));
    } catch (error) {
      if (isApiError(error, 'validation')) {
        const next: ErrorMap = {};
        for (const each of error.fieldErrors) {
          const slot = errorSlot(each.field, sent);
          if (slot !== null) next[slot] ??= each.message;
        }
        if (Object.keys(next).length > 0) {
          showErrors(next);
          status.failAtField();
          return;
        }
      }
      // 끝난 세션은 상태 줄의 공통 함수가 가린다
      if (isConflict(error)) {
        const kept = (await onConflict().catch(() => undefined)) === 'kept';
        status.fail(error, { reloaded: true, kept });
      } else if (isSessionEnded(error)) status.fail(error);
      else status.fail(describeAiError(error, t));
    } finally {
      setSaving(false);
    }
  };

  return (
    <AdminForm guardLeave={guard} onSubmit={(event) => void submit(event)}>
      {readOnly && <Notice tone="info">{t('kasl.ai.glossary.readOnly')}</Notice>}
      <section aria-labelledby={termsId} className="flex flex-col gap-4">
        <h2 id={termsId} className="text-lg font-bold">
          {t('kasl.ai.glossary.terms')}
        </h2>
        <p className="text-text-muted">{t('kasl.ai.glossary.terms.help')}</p>
        {rows.length === 0 ? (
          <p className="text-text-muted">{t('kasl.ai.glossary.terms.empty')}</p>
        ) : (
          <div className="md:border-line md:rounded-card bg-surface md:overflow-x-auto md:border">
            <table className="w-full border-collapse max-md:block" data-kasl-ai-glossary-table="">
              <caption className="sr-only">{t('kasl.ai.glossary.caption')}</caption>
              <thead className="max-md:hidden">
                <tr>
                  <th scope="col" className={`${HEAD} w-16`}>
                    {t('kasl.ai.glossary.column.number')}
                  </th>
                  <th scope="col" className={HEAD}>
                    {t('kasl.ai.glossary.column.term')}
                  </th>
                  {glossary.locales.map((locale) => (
                    <th key={locale} scope="col" className={HEAD}>
                      {t('kasl.ai.glossary.column.translation', {
                        language: languageName(locale),
                      })}
                    </th>
                  ))}
                  {!readOnly && (
                    <th scope="col" className={`${HEAD} w-28`}>
                      {t('kasl.ai.glossary.column.remove')}
                    </th>
                  )}
                </tr>
              </thead>
              <tbody ref={listRef} className="max-md:flex max-md:flex-col max-md:gap-3">
                {rows.map((row, index) => (
                  <tr
                    key={row.key}
                    className="border-line max-md:rounded-card border-b last:border-b-0 max-md:block max-md:border max-md:p-3"
                    data-kasl-ai-glossary-row=""
                  >
                    <td className={`${CELL} text-text-muted pt-4 tabular-nums max-md:hidden`}>
                      {index + 1}
                    </td>
                    <td className={CELL}>
                      <CellField
                        label={t('kasl.ai.glossary.term', { number: index + 1 })}
                        value={row.term}
                        error={errors[`${row.key}:term`]}
                        readOnly={readOnly}
                        setRef={cellRef(`${row.key}:term`)}
                        {...(index === rows.length - 1 ? { inputRef: firstNewRef } : {})}
                        onChange={(value) => {
                          change(row.key, `${row.key}:term`, (current) => ({
                            ...current,
                            term: value,
                          }));
                        }}
                      />
                    </td>
                    {glossary.locales.map((locale) => (
                      <td key={locale} className={CELL}>
                        <CellField
                          label={t('kasl.ai.glossary.translation', {
                            number: index + 1,
                            language: languageName(locale),
                          })}
                          value={row.translations[locale] ?? ''}
                          error={errors[`${row.key}:${locale}`]}
                          readOnly={readOnly}
                          lang={locale}
                          setRef={cellRef(`${row.key}:${locale}`)}
                          onChange={(value) => {
                            // 번역이 하나라도 생기면 "번역 없음" 오류는 첫 번역 칸에 있다
                            const first = glossary.locales[0] ?? locale;
                            change(row.key, `${row.key}:${first}`, (current) => ({
                              ...current,
                              translations: { ...current.translations, [locale]: value },
                            }));
                          }}
                        />
                      </td>
                    ))}
                    {!readOnly && (
                      <td className={`${CELL} md:pt-2.5`}>
                        <Button
                          size="sm"
                          onClick={() => {
                            setRows((current) => current.filter((entry) => entry.key !== row.key));
                            markEdited();
                            announce(t('kasl.ai.glossary.removed', { number: index + 1 }));
                            focusNext(index);
                          }}
                        >
                          {t('kasl.ai.glossary.remove', { number: index + 1 })}
                        </Button>
                      </td>
                    )}
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
        {!readOnly && (
          <div className="flex flex-wrap gap-2">
            <Button
              ref={fallbackRef}
              size="sm"
              onClick={() => {
                const key = nextKey.current;
                nextKey.current += 1;
                setRows((current) => [...current, { key, term: '', translations: {} }]);
                markEdited();
                setAdded((count) => count + 1);
              }}
            >
              {t('kasl.ai.glossary.add')}
            </Button>
            {rows.length > 1 && (
              <Button
                size="sm"
                onClick={() => {
                  setRows((current) =>
                    [...current].sort((a, b) => a.term.trim().localeCompare(b.term.trim(), 'ko')),
                  );
                  markEdited();
                  announce(t('kasl.ai.glossary.sorted'));
                }}
              >
                {t('kasl.ai.glossary.sort')}
              </Button>
            )}
          </div>
        )}
      </section>
      <TextAreaField
        label={t('kasl.ai.glossary.keep')}
        help={t('kasl.ai.glossary.keep.help')}
        autoComplete="off"
        rows={4}
        readOnly={readOnly}
        value={keep}
        error={errors['keep']}
        inputRef={keepRef}
        onChange={(value) => {
          setKeep(value);
          markEdited();
          setErrors((current) => {
            const rest = { ...current };
            delete rest['keep'];
            return rest;
          });
        }}
      />
      {!readOnly && (
        <div>
          <Button type="submit" variant="primary" aria-disabled={saving ? true : undefined}>
            {t('kasl.ai.glossary.save')}
          </Button>
        </div>
      )}
    </AdminForm>
  );
}
