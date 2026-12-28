import type { RefObject } from 'react';
import { TextAreaField } from '../AdminForm.tsx';
import { useKaslAdminT } from '../messages/index.ts';

/**
 * 조치 내역 칸. 결과가 "거둬들임"이면 거둬들인 경로와 사유를 적는 필수 칸이 된다.
 * 탈퇴 회원 글의 결정(`WithdrawnContentDecision`)도 쓴다
 */
export function ActionNoteField({
  withdrawing,
  replacing,
  value,
  error,
  inputRef,
  onChange,
}: {
  withdrawing: boolean;
  /** 앞서 결정하며 적은 내역을 고치는지. 바꾸거나 지운 글은 어디에도 남지 않으므로 그 사실을 알린다 */
  replacing: boolean;
  value: string;
  error: string | undefined;
  inputRef: RefObject<HTMLTextAreaElement | null>;
  onChange: (value: string) => void;
}) {
  const t = useKaslAdminT();
  return (
    <TextAreaField
      label={t(
        withdrawing
          ? 'kasl.privacyRequests.field.withdrawalNote'
          : 'kasl.privacyRequests.field.actionNote',
      )}
      help={[
        t(
          withdrawing
            ? 'kasl.privacyRequests.field.withdrawalNote.help'
            : 'kasl.privacyRequests.field.actionNote.help',
        ),
        ...(replacing ? [t('kasl.privacyRequests.field.actionNote.replacing')] : []),
      ].join(' ')}
      {...(withdrawing
        ? { moreHelp: t('kasl.privacyRequests.field.withdrawalNote.help.more') }
        : {})}
      required={withdrawing}
      rows={2}
      maxLength={500}
      autoComplete="off"
      value={value}
      error={error}
      inputRef={inputRef}
      onChange={onChange}
    />
  );
}
