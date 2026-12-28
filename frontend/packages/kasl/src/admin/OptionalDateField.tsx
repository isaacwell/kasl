import type { ReactNode, Ref } from 'react';
import { RadioGroupField, TextField } from './AdminForm.tsx';

/** 날짜를 정하지 않음(`none`) 또는 정함(`date`) */
export type OptionalDateMode = 'none' | 'date';

export interface OptionalDateFieldProps {
  /** 라디오 묶음의 이름(같은 화면에서 겹치지 않게) */
  name: string;
  /** 묶음의 제목(예: "사용 기한") */
  label: string;
  /** 왜 묻는지, 고르면 무엇이 바뀌는지 */
  help?: ReactNode;
  /** 접어 두는 보조 도움말((?) 버튼) */
  moreHelp?: ReactNode;
  /** 날짜를 정하지 않는 선택지의 이름(예: "제한 없음") */
  noneLabel: string;
  /** 날짜를 정하는 선택지의 이름(예: "기한 정함") */
  dateLabel: string;
  /** 날짜 칸의 이름(예: "사용 기간의 마지막 날") */
  dateFieldLabel: string;
  dateHelp?: ReactNode;
  mode: OptionalDateMode;
  onModeChange: (mode: OptionalDateMode) => void;
  /** 날짜(`YYYY-MM-DD`) */
  date: string;
  onDateChange: (date: string) => void;
  /** 날짜 칸의 오류 */
  error?: string | undefined;
  dateRef?: Ref<HTMLInputElement>;
  min?: string;
  max?: string;
}

/**
 * "제한 없음 / 기한 정함"처럼 빈칸이 하나의 선택인 날짜 칸. "비워 두면 제한 없음" 안내 대신
 * 두 길을 선택지로 보이고, 날짜를 정하는 쪽을 고르면 그 아래에 날짜 칸(필수)이 나온다. 처음 선택은 화면이 정한 기본값이다.
 */
export function OptionalDateField({
  name,
  label,
  help,
  moreHelp,
  noneLabel,
  dateLabel,
  dateFieldLabel,
  dateHelp,
  mode,
  onModeChange,
  date,
  onDateChange,
  error,
  dateRef,
  min,
  max,
}: OptionalDateFieldProps) {
  return (
    <div className="flex flex-col gap-3">
      <RadioGroupField
        label={label}
        {...(help === undefined ? {} : { help })}
        {...(moreHelp === undefined ? {} : { moreHelp })}
        name={name}
        value={mode}
        onChange={(value) => {
          onModeChange(value === 'date' ? 'date' : 'none');
        }}
        options={[
          { value: 'none', label: noneLabel },
          { value: 'date', label: dateLabel },
        ]}
      />
      {mode === 'date' && (
        <TextField
          label={dateFieldLabel}
          {...(dateHelp === undefined ? {} : { help: dateHelp })}
          type="date"
          required
          autoComplete="off"
          {...(min === undefined ? {} : { min })}
          {...(max === undefined ? {} : { max })}
          value={date}
          error={error}
          {...(dateRef === undefined ? {} : { inputRef: dateRef })}
          onChange={onDateChange}
        />
      )}
    </div>
  );
}
