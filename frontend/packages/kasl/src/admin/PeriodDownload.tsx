import { type ReactNode, useRef, useState } from 'react';
import type { DownloadedFile } from '../api/client.ts';
import { focusByCode } from '../headless/a11y/focus.tsx';
import { withinExportPeriod } from '../i18n/format.ts';
import { FieldRow, TextAreaField, TextField } from './AdminForm.tsx';
import { Button } from './Button.tsx';
import { FormDialog } from './FormDialog.tsx';
import { useManageAction } from './manage/actions.ts';
import { useKaslAdminT } from './messages/index.ts';
import { useFieldErrors } from './privacy/field-errors.ts';
import { useReasonHelp } from './reason-help.ts';
import { saveBlob } from './review/review-api.ts';

export interface PeriodDownloadProps {
  /** 버튼, 대화상자 제목, 제출 버튼의 글(동작 이름) */
  label: string;
  /** 파일에 무엇이 담기는지, 사유가 어디에 남는지 */
  description: ReactNode;
  /** 기간 칸 아래의 설명 */
  periodHelp?: string;
  /** 처음 채워 둘 기간(`YYYY-MM-DD`). `to`는 고를 수 있는 마지막 날이기도 하다 */
  initial: () => { from: string; to: string };
  /** 응답에 파일 이름이 없을 때 쓸 이름 */
  fallbackName: string;
  download: (from: string, to: string, reason: string) => Promise<DownloadedFile>;
}

/**
 * 목록 위의 기간별 다운로드. 버튼을 누르면 기간과 사유를 함께 받는 대화상자가 열린다: 목록과 입력 폼이 한 화면에 섞이지 않는다.
 * 한 번에 1년까지이고, 받은 뒤에 닫는다. 거절되면 적은 값과 함께 열려 있다.
 */
export function PeriodDownload(props: PeriodDownloadProps) {
  const [open, setOpen] = useState(false);
  return (
    <>
      <Button
        onClick={() => {
          setOpen(true);
        }}
      >
        {props.label}
      </Button>
      {open && (
        <PeriodDownloadDialog
          {...props}
          onClose={() => {
            setOpen(false);
          }}
        />
      )}
    </>
  );
}

interface Errors {
  from?: string;
  to?: string;
  reason?: string;
}

function PeriodDownloadDialog({
  label,
  description,
  periodHelp,
  initial,
  fallbackName,
  download,
  onClose,
}: PeriodDownloadProps & { onClose: () => void }) {
  const t = useKaslAdminT();
  const reasonHelp = useReasonHelp();
  const [start] = useState(initial);
  const [from, setFrom] = useState(start.from);
  const [to, setTo] = useState(start.to);
  const [reason, setReason] = useState('');
  const [errors, setErrors] = useFieldErrors<Errors>({ from, to: `${from} ${to}`, reason });
  const fromRef = useRef<HTMLInputElement>(null);
  const toRef = useRef<HTMLInputElement>(null);
  const reasonRef = useRef<HTMLTextAreaElement>(null);
  const { busy, run } = useManageAction();

  const submit = () => {
    const found: Errors = {};
    if (from === '') found.from = t('kasl.periodDownload.required');
    if (to === '') found.to = t('kasl.periodDownload.required');
    else if (from !== '' && to < from) found.to = t('kasl.audit.filter.period.order');
    else if (from !== '' && !withinExportPeriod(from, to)) {
      found.to = t('kasl.periodDownload.tooLong');
    }
    if (reason.trim() === '') found.reason = t('kasl.reason.required');
    setErrors(found);
    const target =
      found.from !== undefined
        ? fromRef.current
        : found.to !== undefined
          ? toRef.current
          : found.reason !== undefined
            ? reasonRef.current
            : null;
    if (target !== null) {
      focusByCode(target);
      return;
    }
    run(async () => {
      const file = await download(from, to, reason.trim());
      const name = file.filename ?? fallbackName;
      saveBlob(file.blob, name);
      onClose();
      return t('kasl.periodDownload.done', { name });
    });
  };

  return (
    <FormDialog
      title={label}
      description={description}
      submitLabel={label}
      busy={busy}
      onSubmit={submit}
      onClose={onClose}
    >
      <FieldRow>
        <TextField
          label={t('kasl.audit.filter.from')}
          width="sm"
          type="date"
          autoComplete="off"
          required
          max={start.to}
          value={from}
          error={errors.from}
          inputRef={fromRef}
          onChange={setFrom}
        />
        <TextField
          label={t('kasl.audit.filter.to')}
          width="sm"
          type="date"
          autoComplete="off"
          required
          max={start.to}
          value={to}
          error={errors.to}
          inputRef={toRef}
          onChange={setTo}
        />
      </FieldRow>
      {periodHelp !== undefined && <p className="text-text-muted">{periodHelp}</p>}
      <TextAreaField
        label={t('kasl.reason.label')}
        help={reasonHelp(t('kasl.reason.example.download'))}
        required
        autoComplete="off"
        value={reason}
        error={errors.reason}
        inputRef={reasonRef}
        onChange={setReason}
      />
    </FormDialog>
  );
}
