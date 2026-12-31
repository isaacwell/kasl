import { Table } from '../../src/ui/index.ts';

interface Session {
  date: string;
  title: string;
  place: string;
  speaker: string;
  seats: number;
  fee: string;
}

const SESSIONS: readonly Session[] = [
  {
    date: '1월 10일',
    title: '새해 계획 세우기',
    place: '본관 2층 회의실',
    speaker: '김하늘',
    seats: 30,
    fee: '무료',
  },
  {
    date: '2월 14일',
    title: '함께 읽는 책 모임',
    place: '도서관 세미나실',
    speaker: '이바다',
    seats: 15,
    fee: '5,000원',
  },
  {
    date: '3월 7일',
    title: '봄맞이 걷기',
    place: '시민공원 정문',
    speaker: '박들판',
    seats: 50,
    fee: '무료',
  },
];

/** 데이터 표: 열이 많아 좁은 화면에서는 표 상자 안에서만 가로로 스크롤한다. 날짜·이름·금액의 열은 줄바꿈하지 않는다 */
export function TableDemo() {
  return (
    <Table
      caption="2026년 상반기 모임 일정"
      rows={SESSIONS}
      getRowKey={(row) => row.date}
      columns={[
        { key: 'date', header: '날짜', cell: (row) => row.date, rowHeader: true, nowrap: true },
        { key: 'title', header: '모임', cell: (row) => row.title },
        { key: 'place', header: '장소', cell: (row) => row.place },
        { key: 'speaker', header: '진행', cell: (row) => row.speaker, nowrap: true },
        { key: 'seats', header: '정원(명)', cell: (row) => row.seats, align: 'end' },
        { key: 'fee', header: '참가비', cell: (row) => row.fee, align: 'end', nowrap: true },
      ]}
    />
  );
}
