import { type ReactNode, useRef, useState } from 'react';
import { focusByCode } from '../../headless/a11y/focus.tsx';
import { ConfirmDialog } from '../AdminDialog.tsx';
import { CheckboxField } from '../AdminForm.tsx';
import { useKaslAdminT } from '../messages/index.ts';
import { type MailPreview, MailPreviewText } from './MailPreviewPanel.tsx';

export interface ConfirmedMail {
  /** 같은 글을 가리키는 이름(언어 태그) */
  id: string;
  /** 언어가 둘 이상일 때의 이름("한국어 통지문 5명"). 하나면 없다 */
  label?: string;
  preview: MailPreview;
  lang?: string;
}

export interface SendConfirmDialogProps {
  open: boolean;
  title: string;
  /** 누구 몇 명에게 무엇을 보내는지 */
  description: string;
  /** 전송되는 이메일. 화면의 미리보기와 같은 값을 준다 */
  mails: readonly ConfirmedMail[];
  /** 되돌릴 수 없다는 글 */
  irreversible: string;
  /** 확인 칸의 글 */
  agreeLabel: string;
  /** 확인 칸을 체크하지 않고 눌렀을 때의 글 */
  agreeRequired: string;
  /** 확인 버튼의 글(동작과 사람 수) */
  confirmLabel: string;
  /** 테스트 발송처럼 이 창에서 함께 보일 것 */
  children?: ReactNode;
  busy: boolean;
  onConfirm: () => void;
  onCancel: () => void;
}

/**
 * 여러 사람에게 이메일을 보내기 전의 마지막 확인. 받는 사람 수, 전송되는 제목과 본문 전체, 되돌릴 수 없다는 것을 보이고
 * 확인 칸을 체크해야 보낸다. 처음 초점은 [취소]다. 본문은 대화상자의 설명이 아니라 내용에 두어, 열릴 때 통째로 읽히지 않는다
 */
export function SendConfirmDialog({
  open,
  title,
  description,
  mails,
  irreversible,
  agreeLabel,
  agreeRequired,
  confirmLabel,
  children,
  busy,
  onConfirm,
  onCancel,
}: SendConfirmDialogProps) {
  const t = useKaslAdminT();
  const [agreed, setAgreed] = useState(false);
  const [error, setError] = useState<string | undefined>(undefined);
  const agreeRef = useRef<HTMLInputElement>(null);
  // 열 때마다 확인을 새로 받는다
  const [wasOpen, setWasOpen] = useState(open);
  if (wasOpen !== open) {
    setWasOpen(open);
    setAgreed(false);
    setError(undefined);
  }
  return (
    <ConfirmDialog
      open={open}
      danger
      busy={busy}
      title={title}
      description={description}
      confirmLabel={confirmLabel}
      onCancel={onCancel}
      onConfirm={() => {
        if (!agreed) {
          setError(agreeRequired);
          if (agreeRef.current !== null) focusByCode(agreeRef.current);
          return;
        }
        onConfirm();
      }}
    >
      <div className="flex flex-col gap-4">
        {/* 창보다 긴 본문은 이 칸 안에서 넘긴다: 키보드로 넘길 수 있게 초점을 받는다 */}
        <div
          role="group"
          aria-label={t('kasl.mailPreview.confirm')}
          // eslint-disable-next-line jsx-a11y/no-noninteractive-tabindex
          tabIndex={0}
          className="border-line rounded-card flex max-h-96 min-h-32 flex-col gap-4 overflow-y-auto border p-3"
          data-kasl-mail-confirm=""
        >
          {mails.map((mail) =>
            mail.label === undefined ? (
              <MailPreviewText
                key={mail.id}
                preview={mail.preview}
                {...(mail.lang === undefined ? {} : { lang: mail.lang })}
              />
            ) : (
              <section key={mail.id} className="flex flex-col gap-2">
                <h3 className="font-bold">{mail.label}</h3>
                <MailPreviewText
                  preview={mail.preview}
                  {...(mail.lang === undefined ? {} : { lang: mail.lang })}
                />
              </section>
            ),
          )}
        </div>
        {children}
        <p className="font-bold">{irreversible}</p>
        <CheckboxField
          label={agreeLabel}
          required
          value={agreed}
          error={error}
          inputRef={agreeRef}
          onChange={(value) => {
            setAgreed(value);
            setError(undefined);
          }}
        />
      </div>
    </ConfirmDialog>
  );
}
