import { useT } from '@isaacwell/kasl/headless';
import { DateText } from '@isaacwell/kasl/site-ui';
import { i18n } from '../../i18n.ts';
import type { ExamplePostSummary } from './types.ts';

/*
 * 행사 날짜와 장소: 기본 게시판에 없는 이 기능만의 항목이다. 공개 목록·태그별 목록·상세, 관리자 미리보기와 목록이 함께 쓴다.
 * 기능에 이 항목이 없으면 이 파일과 부르는 자리를 지운다 (`docs/recipes/post.md`의 행사 날짜와 장소 표).
 */

type EventDates = Pick<ExamplePostSummary, 'startsOn' | 'endsOn'>;

/**
 * 행사 날짜. 종료일이 없거나 시작일과 같으면 하루만 적는다.
 * 값은 시각이 없는 날짜(`YYYY-MM-DD`)이고 `DateText`가 한국 시간으로 적으므로, 보는 사람의 시간대에 따라 하루가 밀리지 않는다.
 */
export function ExamplePostEventDates({ startsOn, endsOn }: EventDates) {
  const t = useT(i18n);
  return (
    <>
      <span className="whitespace-nowrap">
        <DateText value={startsOn} />
      </span>
      {endsOn !== null && endsOn !== startsOn && (
        <>
          {' '}
          <span className="whitespace-nowrap">
            {`${t('site.example-post.event.until')} `}
            <DateText value={endsOn} />
          </span>
        </>
      )}
    </>
  );
}

export interface ExamplePostEventProps {
  post: EventDates & Pick<ExamplePostSummary, 'venue'>;
  className?: string;
}

/** 이름과 값의 목록(`<dl>`)이다: 화면에도 화면 낭독기에도 "행사 날짜", "장소"라는 이름과 함께 나온다 */
export function ExamplePostEvent({ post, className = '' }: ExamplePostEventProps) {
  const t = useT(i18n);
  return (
    <dl className={`flex flex-wrap gap-x-6 gap-y-1 ${className}`} data-example-post-event="">
      <div className="flex flex-wrap gap-x-2">
        <dt className="font-bold">{t('site.example-post.event.dates')}</dt>
        <dd>
          <ExamplePostEventDates startsOn={post.startsOn} endsOn={post.endsOn} />
        </dd>
      </div>
      <div className="flex flex-wrap gap-x-2">
        <dt className="font-bold">{t('site.example-post.event.venue')}</dt>
        <dd>{post.venue}</dd>
      </div>
    </dl>
  );
}
