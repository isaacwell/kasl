import { type Ref, useId, useRef, useState } from 'react';
import { fieldErrorsFromApi } from '../../api/form-errors.ts';
import { focusByCode } from '../../headless/a11y/focus.tsx';
import { formatNumber } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { HelpParagraph, labelClass } from '../../ui/form.tsx';
import { SelectField, TextField } from '../AdminForm.tsx';
import { Button } from '../Button.tsx';
import { describeManageError } from '../manage/actions.ts';
import { useKaslAdminT } from '../messages/index.ts';
import {
  type DataSubjectCondition,
  type DataSubjectContext,
  type DataSubjectGroupPreview,
  type DataSubjectKind,
  useDataSubjectsApi,
} from './data-subjects-api.ts';

export interface DataSubjectGroupValue {
  /** 칸 이름 → 입력한 값. 빈 칸은 넣지 않는다 */
  condition: DataSubjectCondition;
  /** 명단 기준일(한국 날짜). 고르지 않았으면 빈 글 */
  asOf: string;
}

export const EMPTY_DATA_SUBJECT_GROUP: DataSubjectGroupValue = { condition: {}, asOf: '' };

/**
 * 묶음(전체·조건) 입력. 종류가 주는 조건 칸(`groupFields`: 날짜·선택·글)을 그리고, 명단 기준일과
 * [인원 미리 보기](`group-preview`)를 둔다. 조건을 비우면 그 종류의 전체다. 미리 본 인원과 요약은 `role="status"`로 알린다.
 * 제공 대장의 대상 구역(`ProvisionScopes.tsx`)과 명단 다시 만들기가 쓴다. 미리 본 인원은 `onPreviewed`로 부모에 알린다.
 */
export function DataSubjectGroupFields({
  context,
  kind,
  value,
  onChange,
  today,
  asOfError,
  onPreviewed,
  recipientId = null,
  previewNeededBy,
  previewRef,
}: {
  context: DataSubjectContext;
  /** 묶음을 줄 수 있는 종류(`canGroup`) */
  kind: DataSubjectKind;
  value: DataSubjectGroupValue;
  onChange: (value: DataSubjectGroupValue) => void;
  /** 기준일의 마지막 날(한국 날짜의 오늘). 없으면 막지 않는다 */
  today?: string;
  /** 부모 폼이 정한 기준일 오류(저장할 때) */
  asOfError?: string | undefined;
  /**
   * 미리 본 인원과 요약을 부모에 알린다(인원 확인). 조건이나 기준일을 바꾸면 null로 알린다(다시 미리 봐야 한다)
   */
  onPreviewed?: (preview: DataSubjectGroupPreview | null) => void;
  /** 제공받는 자 목록의 회차이면 그 항목. 동의 근거 항목이면 서버가 동의한 사람만 센다 */
  recipientId?: number | null;
  /**
   * 부모 폼이 "인원을 미리 보고 확인해 주세요"를 냈으면 그 오류 글의 id. [인원 미리 보기]가 그 글을 설명으로 잇고
   * 오류 초점의 대상이 된다(`data-kasl-preview-needed`): Enter로 바로 미리 볼 수 있다
   */
  previewNeededBy?: string | undefined;
  /** [인원 미리 보기] 버튼. 부모가 오류 초점을 옮길 때 쓴다 */
  previewRef?: Ref<HTMLButtonElement>;
}) {
  const t = useKaslAdminT();
  const locale = useLocale();
  const api = useDataSubjectsApi();
  const legendId = useId();
  const asOfRef = useRef<HTMLInputElement>(null);
  const [preview, setPreview] = useState<string>('');
  const [previewError, setPreviewError] = useState<string | undefined>(undefined);
  const [busy, setBusy] = useState(false);

  const setCondition = (name: string, next: string) => {
    const others = Object.entries(value.condition).filter(([each]) => each !== name);
    const condition = Object.fromEntries(next.trim() === '' ? others : [...others, [name, next]]);
    setPreview('');
    onPreviewed?.(null);
    onChange({ ...value, condition });
  };

  const run = () => {
    if (busy) return;
    if (value.asOf === '') {
      setPreviewError(t('kasl.dataSubjects.group.asOf.required'));
      if (asOfRef.current !== null) focusByCode(asOfRef.current);
      return;
    }
    setPreviewError(undefined);
    setBusy(true);
    onPreviewed?.(null);
    setPreview(t('kasl.dataSubjects.group.previewing'));
    api
      .groupPreview({
        context,
        type: kind.type,
        condition: value.condition,
        asOf: value.asOf,
        ...(recipientId === null ? {} : { recipientId }),
      })
      .then(
        (result) => {
          onPreviewed?.(result);
          setPreview(
            t('kasl.dataSubjects.group.result', {
              summary: result.summary,
              count: formatNumber(result.count, locale),
            }),
          );
        },
        (problem: unknown) => {
          const fields = fieldErrorsFromApi<{ asOf: string }>(problem);
          if (fields?.asOf !== undefined) {
            setPreview('');
            setPreviewError(fields.asOf);
            if (asOfRef.current !== null) focusByCode(asOfRef.current);
            return;
          }
          setPreview(
            describeManageError(problem, t)?.message ?? t('kasl.dataSubjects.group.failed'),
          );
        },
      )
      .finally(() => {
        setBusy(false);
      });
  };

  const legend = t('kasl.dataSubjects.group.legend', { kind: kind.label });
  return (
    <div
      role="group"
      aria-labelledby={legendId}
      className="border-line rounded-card flex flex-col gap-4 border p-4"
      data-kasl-data-subject-group={kind.type}
    >
      <div id={legendId} className={labelClass}>
        {legend}
      </div>
      <HelpParagraph className="text-text-muted text-help" subject={legend}>
        {t('kasl.dataSubjects.group.help')}
      </HelpParagraph>
      {kind.groupFields.map((field) =>
        field.kind === 'select' ? (
          <SelectField
            key={field.name}
            label={field.label}
            width="md"
            value={value.condition[field.name] ?? ''}
            onChange={(next) => {
              setCondition(field.name, next);
            }}
            options={[
              { value: '', label: t('kasl.dataSubjects.group.any') },
              ...(field.options ?? []),
            ]}
          />
        ) : (
          <TextField
            key={field.name}
            label={field.label}
            type={field.kind === 'date' ? 'date' : 'text'}
            width={field.kind === 'date' ? 'sm' : 'lg'}
            autoComplete="off"
            {...(field.kind === 'text' ? { maxLength: 200 } : {})}
            value={value.condition[field.name] ?? ''}
            onChange={(next) => {
              setCondition(field.name, next);
            }}
          />
        ),
      )}
      <TextField
        label={t('kasl.dataSubjects.group.asOf')}
        help={t('kasl.dataSubjects.group.asOf.help')}
        moreHelp={t('kasl.dataSubjects.group.asOf.help.more')}
        required
        type="date"
        width="sm"
        autoComplete="off"
        {...(today === undefined ? {} : { max: today })}
        value={value.asOf}
        error={previewError ?? asOfError}
        inputRef={asOfRef}
        onChange={(next) => {
          setPreview('');
          onPreviewed?.(null);
          onChange({ ...value, asOf: next });
        }}
      />
      <div className="flex flex-col items-start gap-2">
        <Button
          {...(previewRef === undefined ? {} : { ref: previewRef })}
          aria-disabled={busy ? true : undefined}
          aria-describedby={previewNeededBy}
          data-kasl-preview-needed={previewNeededBy === undefined ? undefined : ''}
          onClick={run}
        >
          {t('kasl.dataSubjects.group.preview')}
        </Button>
        <p role="status" data-kasl-data-subject-group-preview="">
          {preview}
        </p>
      </div>
    </div>
  );
}
