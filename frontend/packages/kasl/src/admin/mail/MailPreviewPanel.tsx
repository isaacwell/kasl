import { type ReactNode, useId } from 'react';
import type { components } from '../../api/generated/schema.ts';
import { HelpParagraph } from '../../ui/form.tsx';
import { Button } from '../Button.tsx';
import { useKaslAdminT } from '../messages/index.ts';

/** 서버가 실제 메일을 만드는 코드로 만든 결과(`MailPreview`). 화면은 글을 만들거나 고치지 않는다 */
export type MailPreview = components['schemas']['MailPreview'];

export interface MailPreviewPanelProps {
  /** 보여 줄 메일. 새로 만드는 중이거나 만들지 못했으면 null: 옛 내용을 남겨 두지 않는다 */
  preview: MailPreview | null;
  /** 구역의 제목. 기본 "받는 사람이 보는 이메일" */
  title?: string;
  /** 제목 아래의 설명. 기본은 "실제로 전송되는 이메일"이라는 글이고, null이면 두지 않는다 */
  help?: string | null;
  headingLevel?: 2 | 3 | 4;
  /** 미리보기를 만들지 못했는지. 다시 만드는 버튼을 보인다 */
  failed?: boolean;
  onRetry?: () => void;
  /** 글의 언어. 화면 낭독기가 그 언어로 읽는다 */
  lang?: string;
  /** 미리보기 아래에 둘 것(테스트 발송 등) */
  children?: ReactNode;
}

/**
 * 받는 사람이 보게 될 이메일(보내는 사람, 제목, 본문 전체). 본문은 글자 그대로 줄을 바꿔 보인다.
 *
 * 다시 만드는 동안 옛 글을 지운다: 고치기 전의 글을 보고 보내는 일이 없게 한다. 바뀐 것을 알리지 않는다(입력을 방해하지 않게).
 * 제목으로 찾아갈 수 있는 구역이다.
 */
export function MailPreviewPanel({
  preview,
  title,
  help,
  headingLevel = 3,
  failed = false,
  onRetry,
  lang,
  children,
}: MailPreviewPanelProps) {
  const t = useKaslAdminT();
  const id = useId();
  const Heading = `h${String(headingLevel)}` as 'h2' | 'h3' | 'h4';
  const heading = title ?? t('kasl.mailPreview.title');
  return (
    <section
      aria-labelledby={id}
      className="border-line rounded-card flex flex-col gap-3 border p-4"
      data-kasl-mail-preview={preview === null ? 'empty' : 'ready'}
    >
      <Heading id={id} className="text-lg font-bold">
        {heading}
      </Heading>
      {help !== null && (
        <HelpParagraph subject={heading}>{help ?? t('kasl.mailPreview.help')}</HelpParagraph>
      )}
      {preview !== null ? (
        <MailPreviewText preview={preview} {...(lang === undefined ? {} : { lang })} />
      ) : failed ? (
        <div className="flex flex-col items-start gap-2">
          <p>{t('kasl.mailPreview.failed')}</p>
          {onRetry !== undefined && (
            <Button size="sm" onClick={onRetry}>
              {t('kasl.mailPreview.retry')}
            </Button>
          )}
        </div>
      ) : (
        <p>{t('kasl.mailPreview.loading')}</p>
      )}
      {children}
    </section>
  );
}

/** 메일 한 통의 보내는 사람, 제목, 본문. 게시문이면 보내는 사람이 없다 */
export function MailPreviewText({ preview, lang }: { preview: MailPreview; lang?: string }) {
  const t = useKaslAdminT();
  return (
    <dl className="flex flex-col gap-2">
      {preview.from !== null && (
        <div>
          <dt className="text-text-muted">{t('kasl.mailPreview.from')}</dt>
          <dd className="wrap-anywhere">{preview.from}</dd>
        </div>
      )}
      <div>
        <dt className="text-text-muted">{t('kasl.mailPreview.subject')}</dt>
        <dd className="font-bold wrap-anywhere" lang={lang} data-kasl-mail-subject="">
          {preview.subject}
        </dd>
      </div>
      <div>
        <dt className="text-text-muted">{t('kasl.mailPreview.body')}</dt>
        <dd className="wrap-anywhere whitespace-pre-wrap" lang={lang} data-kasl-mail-body="">
          {preview.text}
        </dd>
      </div>
    </dl>
  );
}
