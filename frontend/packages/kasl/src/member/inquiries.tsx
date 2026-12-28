import { useQuery } from '@tanstack/react-query';
import { useId, useState } from 'react';
import { apiKey } from '../api/query.ts';
import type { InquiryView } from '../api/types.ts';
import { formatDateTime } from '../i18n/format.ts';
import { useLocale } from '../i18n/react.tsx';
import { InquiryDetails } from '../site/FormReply.tsx';
import { formReplyClassNames } from '../site-ui/classes.ts';
import { MEMBER_INQUIRIES_URL } from './api.ts';
import type { PageContext } from './auth-pages.tsx';
import { useMemberT } from './messages/index.ts';
import type { MemberInquirySummary } from './types.ts';

/*
 * 내 정보의 "내 문의": 로그인해서 낸 1:1 문의(답변하는 공개 폼)의 목록. 하나를 펼치면 질문과 답변을 불러와 보인다.
 * 다른 사람의 문의는 서버가 내주지 않는다(404). 문의는 폼의 보유 기간이 지나면 파기되어 목록에서 사라진다.
 */

function InquiryItem({ context, item }: { context: PageContext; item: MemberInquirySummary }) {
  const { api, classNames, options } = context;
  const { loading: Loading, failed: Failed } = options;
  const t = useMemberT();
  const locale = useLocale();
  const panelId = useId();
  const [open, setOpen] = useState(false);
  const detail = useQuery<InquiryView>({
    queryKey: apiKey(`${MEMBER_INQUIRIES_URL}/${item.id}`),
    queryFn: () => api.inquiry(item.id),
    enabled: open,
  });
  const state = item.answered
    ? t('kasl.member.me.inquiries.answered')
    : t('kasl.member.me.inquiries.waiting');
  return (
    <li data-kasl-member-inquiry={item.id}>
      <p>
        <strong>{item.form}</strong>
        {` · ${formatDateTime(item.receivedAt, locale)} · ${state}`}
      </p>
      <button
        type="button"
        className={classNames.secondaryButton}
        aria-expanded={open}
        aria-controls={panelId}
        onClick={() => {
          setOpen((value) => !value);
        }}
      >
        {open
          ? t('kasl.member.me.inquiries.hide', { form: item.form })
          : t('kasl.member.me.inquiries.show', { form: item.form })}
      </button>
      <div id={panelId} hidden={!open}>
        {open &&
          (detail.isPending ? (
            <Loading />
          ) : detail.isError ? (
            <Failed onRetry={() => void detail.refetch()} />
          ) : (
            <InquiryDetails
              inquiry={detail.data}
              headingLevel={3}
              classNames={{
                inquiry: classNames.form,
                sectionTitle: classNames.label,
                list: classNames.list,
                reply: formReplyClassNames.reply,
                meta: classNames.help,
              }}
            />
          ))}
      </div>
    </li>
  );
}

/** 내 문의 목록 */
export function InquirySection({ context }: { context: PageContext }) {
  const { api, classNames, options } = context;
  const { loading: Loading, failed: Failed } = options;
  const t = useMemberT();
  const headingId = useId();
  const inquiries = useQuery({
    queryKey: apiKey(MEMBER_INQUIRIES_URL),
    queryFn: () => api.inquiries(),
  });
  return (
    <section
      aria-labelledby={headingId}
      className={classNames.section}
      data-kasl-member-inquiries=""
    >
      <h2 id={headingId} className={classNames.sectionTitle}>
        {t('kasl.member.me.inquiries.title')}
      </h2>
      {inquiries.isPending ? (
        <Loading />
      ) : inquiries.isError ? (
        <Failed onRetry={() => void inquiries.refetch()} />
      ) : inquiries.data.length === 0 ? (
        <p>{t('kasl.member.me.inquiries.empty')}</p>
      ) : (
        <ul className={classNames.list}>
          {inquiries.data.map((item) => (
            <InquiryItem key={item.id} context={context} item={item} />
          ))}
        </ul>
      )}
    </section>
  );
}
