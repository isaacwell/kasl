import { useState } from 'react';
import { SearchPicker, type SearchPickerPage } from '../../src/ui/index.ts';

interface Club {
  id: number;
  name: string;
  area: string;
  members: number;
}

const AREAS = ['동구', '서구', '남구', '북구'];
const CLUBS: readonly Club[] = Array.from({ length: 23 }, (_, index) => ({
  id: index + 1,
  name: `${index % 2 === 0 ? '걷기' : '독서'} 모임 ${index + 1}`,
  area: AREAS[index % AREAS.length] ?? '',
  members: 5 + index,
}));
const PAGE_SIZE = 5;

function searchClubs(query: string, page: number): Promise<SearchPickerPage<Club>> {
  const found = CLUBS.filter((club) => club.name.includes(query) || club.area.includes(query));
  return Promise.resolve({
    items: found.slice((page - 1) * PAGE_SIZE, page * PAGE_SIZE),
    page,
    totalPages: Math.ceil(found.length / PAGE_SIZE),
    totalItems: found.length,
  });
}

/** 찾아서 선택하는 칸: 하나를 선택하는 것과 세 개까지 선택하는 것 */
export function SearchPickerDemo() {
  const [main, setMain] = useState<Club[]>([]);
  const [others, setOthers] = useState<Club[]>([]);
  const common = {
    getId: (club: Club) => club.id,
    getName: (club: Club) => club.name,
    nameHeader: '모임 이름',
    describe: (club: Club) => club.area,
    columns: [
      { key: 'area', header: '지역', cell: (club: Club) => club.area, nowrap: true },
      {
        key: 'members',
        header: '회원 수(명)',
        cell: (club: Club) => club.members,
        align: 'end' as const,
      },
    ],
    queryHelp: '모임 이름이나 지역으로 검색할 수 있습니다. 예: 걷기, 동구',
    search: (query: string, { page }: { page: number }) => searchClubs(query, page),
  };
  return (
    <div className="flex flex-col gap-6">
      <SearchPicker
        {...common}
        label="대표 모임"
        openLabel="대표 모임 찾기"
        value={main}
        onChange={setMain}
        required
      />
      <SearchPicker
        {...common}
        label="함께하는 모임"
        openLabel="함께하는 모임 찾기"
        help="세 모임까지 선택할 수 있습니다."
        value={others}
        onChange={setOthers}
        max={3}
      />
    </div>
  );
}
