import { mount } from '@vue/test-utils';
import { ref } from 'vue';
import { describe, expect, it, vi } from 'vitest';
import TimetableView from './TimetableView.vue';
import type { Entry, Section } from './types';

function makeSection(overrides: Partial<Section> = {}): Section {
  return {
    id: 1,
    termId: 3,
    courseId: 100,
    code: '25000340',
    name: '人机交互系统',
    credits: 3,
    department: '软件学院',
    category: '专业核心',
    description: '',
    teacher: '张老师',
    classCode: '01',
    campus: '鼓楼',
    capacity: 60,
    occupied: 40,
    requiredMajor: null,
    requiredYear: null,
    opens: '2026-09-01T00:00:00Z',
    closes: '2026-09-20T00:00:00Z',
    addDeadline: null,
    dropDeadline: null,
    timeKind: 'FIXED',
    status: 'PUBLISHED',
    source: 'ASSIGNED',
    syllabus: '',
    assessment: '',
    calendar: '',
    contentUpdatedAt: null,
    ...overrides,
  };
}

const mockOfficial = ref<Entry[]>([]);

vi.mock('./useTimetable', () => ({
  useTimetable: () => ({
    term: ref({ id: 3, name: '2026-2027 第一学期', weekCount: 16, startsOn: '2026-09-01' }),
    termId: ref(3),
    official: mockOfficial,
    notices: ref([]),
    history: ref([]),
    load: vi.fn(),
    read: vi.fn(),
    loading: ref(false),
    error: ref(''),
    noticeError: ref(''),
    marking: ref([]),
  }),
}));

describe('TimetableView curriculum attribution links', () => {
  it('renders clickable category pills with termId, categoryId, and courseId, plus unmatched fallback', () => {
    mockOfficial.value = [
      {
        section: makeSection({ id: 1, courseId: 101, code: '25000340', name: '人机交互系统' }),
        meetings: [],
        check: { addBlocks: [], dropBlocks: [], warnings: [], schedule: [] },
        attributions: [
          {
            categoryId: 42,
            categoryPath: '学科专业 / 专业核心课程',
            matchSource: 'POOL',
            recognizedCredits: 3,
            countsTowardTotal: true,
            ruleNote: '课程池必选',
            catalogCredits: 3,
          },
          {
            categoryId: 43,
            categoryPath: '学科专业 / 保研核心建议',
            matchSource: 'POOL',
            recognizedCredits: 3,
            countsTowardTotal: false,
            ruleNote: '参考目标',
            catalogCredits: 3,
          },
        ],
      },
      {
        section: makeSection({
          id: 2,
          courseId: 202,
          code: '90213307',
          name: '未匹配课程',
          source: 'SELF',
        }),
        meetings: [],
        check: { addBlocks: [], dropBlocks: [], warnings: [], schedule: [] },
        attributions: [],
      },
    ];

    const wrapper = mount(TimetableView, {
      global: {
        stubs: {
          ScheduleGrid: true,
          RouterLink: {
            props: ['to'],
            template: '<a class="router-link-stub" :data-to="JSON.stringify(to)"><slot /></a>',
          },
        },
      },
    });

    const pills = wrapper.findAll('.tt-attr-pill');
    expect(pills).toHaveLength(2);
    expect(pills[0]!.text()).toContain('专业核心课程');
    expect(pills[0]!.text()).toContain('3学分');
    expect(JSON.parse(pills[0]!.attributes('data-to')!)).toEqual({
      path: '/progress',
      query: { termId: '3', categoryId: '42', courseId: '101' },
    });
    expect(pills[1]!.text()).toContain('保研核心建议');
    expect(JSON.parse(pills[1]!.attributes('data-to')!)).toEqual({
      path: '/progress',
      query: { termId: '3', categoryId: '43', courseId: '101' },
    });

    expect(wrapper.find('.tt-attr-unmatched').text()).toBe('未匹配当前培养方案');
    expect(wrapper.text()).toContain('查看培养进度');
  });
});
