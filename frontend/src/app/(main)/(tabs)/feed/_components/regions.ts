/** 지역 트리 노드. children이 있으면 하위 선택 가능 */
export interface RegionNode {
  name: string;
  children?: RegionNode[];
}

const leaves = (names: string): RegionNode[] => names.split(" ").map((name) => ({ name }));

/**
 * 시/도 > 시/군/구 (일반구가 있는 시는 한 단계 더).
 * 서버가 장소에 저장하는 지역 이름과 같아야 걸러짐: 2025년 2분기 행정구역 경계 기준 (#122)
 */
export const REGION_TREE: RegionNode[] = [
  { name: "서울특별시", children: leaves("강남구 강동구 강북구 강서구 관악구 광진구 구로구 금천구 노원구 도봉구 동대문구 동작구 마포구 서대문구 서초구 성동구 성북구 송파구 양천구 영등포구 용산구 은평구 종로구 중구 중랑구") },
  { name: "부산광역시", children: leaves("강서구 금정구 기장군 남구 동구 동래구 부산진구 북구 사상구 사하구 서구 수영구 연제구 영도구 중구 해운대구") },
  { name: "대구광역시", children: leaves("군위군 남구 달서구 달성군 동구 북구 서구 수성구 중구") },
  { name: "인천광역시", children: leaves("강화군 계양구 남동구 동구 미추홀구 부평구 서구 연수구 옹진군 중구") },
  { name: "광주광역시", children: leaves("광산구 남구 동구 북구 서구") },
  { name: "대전광역시", children: leaves("대덕구 동구 서구 유성구 중구") },
  { name: "울산광역시", children: leaves("남구 동구 북구 울주군 중구") },
  { name: "세종특별자치시" },
  {
    name: "경기도",
    children: [
      { name: "가평군" },
      { name: "고양시", children: leaves("덕양구 일산동구 일산서구") },
      { name: "과천시" },
      { name: "광명시" },
      { name: "광주시" },
      { name: "구리시" },
      { name: "군포시" },
      { name: "김포시" },
      { name: "남양주시" },
      { name: "동두천시" },
      { name: "부천시", children: leaves("소사구 오정구 원미구") },
      { name: "성남시", children: leaves("분당구 수정구 중원구") },
      { name: "수원시", children: leaves("권선구 영통구 장안구 팔달구") },
      { name: "시흥시" },
      { name: "안산시", children: leaves("단원구 상록구") },
      { name: "안성시" },
      { name: "안양시", children: leaves("동안구 만안구") },
      { name: "양주시" },
      { name: "양평군" },
      { name: "여주시" },
      { name: "연천군" },
      { name: "오산시" },
      { name: "용인시", children: leaves("기흥구 수지구 처인구") },
      { name: "의왕시" },
      { name: "의정부시" },
      { name: "이천시" },
      { name: "파주시" },
      { name: "평택시" },
      { name: "포천시" },
      { name: "하남시" },
      { name: "화성시" },
    ],
  },
  { name: "강원특별자치도", children: leaves("강릉시 고성군 동해시 삼척시 속초시 양구군 양양군 영월군 원주시 인제군 정선군 철원군 춘천시 태백시 평창군 홍천군 화천군 횡성군") },
  {
    name: "충청북도",
    children: [
      { name: "괴산군" },
      { name: "단양군" },
      { name: "보은군" },
      { name: "영동군" },
      { name: "옥천군" },
      { name: "음성군" },
      { name: "제천시" },
      { name: "증평군" },
      { name: "진천군" },
      { name: "청주시", children: leaves("상당구 서원구 청원구 흥덕구") },
      { name: "충주시" },
    ],
  },
  {
    name: "충청남도",
    children: [
      { name: "계룡시" },
      { name: "공주시" },
      { name: "금산군" },
      { name: "논산시" },
      { name: "당진시" },
      { name: "보령시" },
      { name: "부여군" },
      { name: "서산시" },
      { name: "서천군" },
      { name: "아산시" },
      { name: "예산군" },
      { name: "천안시", children: leaves("동남구 서북구") },
      { name: "청양군" },
      { name: "태안군" },
      { name: "홍성군" },
    ],
  },
  {
    name: "전북특별자치도",
    children: [
      { name: "고창군" },
      { name: "군산시" },
      { name: "김제시" },
      { name: "남원시" },
      { name: "무주군" },
      { name: "부안군" },
      { name: "순창군" },
      { name: "완주군" },
      { name: "익산시" },
      { name: "임실군" },
      { name: "장수군" },
      { name: "전주시", children: leaves("덕진구 완산구") },
      { name: "정읍시" },
      { name: "진안군" },
    ],
  },
  { name: "전라남도", children: leaves("강진군 고흥군 곡성군 광양시 구례군 나주시 담양군 목포시 무안군 보성군 순천시 신안군 여수시 영광군 영암군 완도군 장성군 장흥군 진도군 함평군 해남군 화순군") },
  {
    name: "경상북도",
    children: [
      { name: "경산시" },
      { name: "경주시" },
      { name: "고령군" },
      { name: "구미시" },
      { name: "김천시" },
      { name: "문경시" },
      { name: "봉화군" },
      { name: "상주시" },
      { name: "성주군" },
      { name: "안동시" },
      { name: "영덕군" },
      { name: "영양군" },
      { name: "영주시" },
      { name: "영천시" },
      { name: "예천군" },
      { name: "울릉군" },
      { name: "울진군" },
      { name: "의성군" },
      { name: "청도군" },
      { name: "청송군" },
      { name: "칠곡군" },
      { name: "포항시", children: leaves("남구 북구") },
    ],
  },
  {
    name: "경상남도",
    children: [
      { name: "거제시" },
      { name: "거창군" },
      { name: "고성군" },
      { name: "김해시" },
      { name: "남해군" },
      { name: "밀양시" },
      { name: "사천시" },
      { name: "산청군" },
      { name: "양산시" },
      { name: "의령군" },
      { name: "진주시" },
      { name: "창녕군" },
      { name: "창원시", children: leaves("마산합포구 마산회원구 성산구 의창구 진해구") },
      { name: "통영시" },
      { name: "하동군" },
      { name: "함안군" },
      { name: "함양군" },
      { name: "합천군" },
    ],
  },
  { name: "제주특별자치도", children: leaves("서귀포시 제주시") },
];

/**
 * fullPath("경기도 수원시 장안구") 형태의 문자열에서 표시용 짧은 레이블 생성.
 * 예) "경기도 수원시 장안구"   → "장안구"
 *     "서울특별시 강남구"         → "강남구"
 *     "서울특별시"                → "서울"  (접미사 제거)
 */
export function regionLabel(fullPath: string): string {
  const parts = fullPath.trim().split(" ");
  const last = parts[parts.length - 1];
  // 최상위(시도)만 선택됐을 때 접미사 제거해서 짧게 표시
  if (parts.length === 1) {
    return last
      .replace("특별자치시", "")
      .replace("특별자치도", "")
      .replace("특별시", "")
      .replace("광역시", "")
      .replace("도", "");
  }
  return last;
}

/** path 배열(예: ["서울특별시","강남구"])에서 해당 노드 찾기 */
export function findNode(path: string[]): RegionNode | null {
  let nodes: RegionNode[] = REGION_TREE;
  let node: RegionNode | null = null;
  for (const segment of path) {
    node = nodes.find((n) => n.name === segment) ?? null;
    if (!node) return null;
    nodes = node.children ?? [];
  }
  return node;
}
