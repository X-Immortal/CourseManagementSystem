import { flushPromises, mount } from '@vue/test-utils';
import { computed, ref } from 'vue';
import { describe, expect, it, vi } from 'vitest';
import type { CategoryProgress, Overview } from '@cms/shared/progress';
import ProgressView from './ProgressView.vue';

const mockQuery = ref<Record<string, string>>({});
const mockData = ref<Overview | null>(null);
const mockTab = ref('plan');

vi.mock('vue-router', () => ({
  useRoute: () => ({
    get query() {
      return mockQuery.value;
    },
  }),
}));

vi.mock('../progress/useStudentProgress', () => ({
  useStudentProgress: () => ({
    data: mockData,
    error: ref(''),
    loading: ref(false),
    reload: vi.fn(),
    termId: ref(3),
    selectedCategory: ref<number | null>(null),
    historyId: ref<number | null>(null),
    recordFilter: ref('all'),
    tab: mockTab,
    orderedCategories: computed(() => mockData.value?.categories ?? []),
    records: computed(() => []),
    zeroContribution: computed(() => 0),
    studyingCount: computed(() => 0),
    drill: vi.fn(),
    filterRecords: vi.fn(),
  }),
}));

function makeCategory(overrides: Partial<CategoryProgress>): CategoryProgress {
  return {
    id: 1,
    parentId: null,
    depth: 0,
    path: '学科专业',
    name: '学科专业',
    minCredits: 20,
    minCourses: 0,
    choiceMode: 'ALL',
    minSubgroups: 0,
    requirementLevel: 'GRADUATION',
    status: 'IN_PROGRESS',
    satisfiedBy: null,
    notes: '',
    counts: {
      completedCredits: 10,
      studyingCredits: 3,
      remainingCredits: 10,
      completedCourses: 3,
      studyingCourses: 1,
      remainingCourses: 0,
    },
    poolCredits: 20,
    poolCourses: 0,
    missingRequired: [],
    studyingRequired: [],
    actionableMissing: [],
    courses: [],
    ...overrides,
  };
}

describe('ProgressView category deep-link focus', () => {
  it('expands ancestor chain and satisfied leaf, scrolls into view, and highlights category and course', async () => {
    const scrollIntoView = vi.fn();
    Element.prototype.scrollIntoView = scrollIntoView;

    mockQuery.value = { termId: '3', categoryId: '20', courseId: '101' };
    mockTab.value = 'results';
    mockData.value = {
      version: {
        id: 1,
        code: 'SE-2024',
        name: '2024级软件工程培养方案',
        entryYear: 2024,
        major: '软件工程',
        studyType: '普通主修',
        minCredits: 150,
        notes: '',
      },
      counts: {
        completedCredits: 90,
        studyingCredits: 12,
        remainingCredits: 60,
        completedCourses: 30,
        studyingCourses: 4,
        remainingCourses: 2,
      },
      pendingConfirmation: 0,
      pendingRecognition: 0,
      categories: [
        makeCategory({ id: 10, parentId: null, depth: 0, path: '学科专业', name: '学科专业' }),
        makeCategory({
          id: 20,
          parentId: 10,
          depth: 1,
          path: '学科专业 / 专业核心课程',
          name: '专业核心课程',
          status: 'SATISFIED',
          counts: {
            completedCredits: 20,
            studyingCredits: 3,
            remainingCredits: 0,
            completedCourses: 6,
            studyingCourses: 1,
            remainingCourses: 0,
          },
          courses: [
            {
              courseId: 101,
              code: '25000340',
              name: '人机交互系统',
              required: true,
              status: 'STUDYING',
              catalogCredits: 3,
              recognizedCredits: 3,
              ruleNote: '课程池必选',
              offeringStatus: 'OFFERED_CURRENT_TERM',
              currentSections: 1,
              offeringTermName: null,
              sectionId: 501,
              classCode: '01',
              source: 'ASSIGNED',
            },
          ],
        }),
      ],
      studying: [],
      confirmed: [],
    };

    const wrapper = mount(ProgressView, {
      attachTo: document.body,
      global: {
        stubs: {
          RouterLink: {
            props: ['to'],
            template: '<a><slot /></a>',
          },
          ResultHistory: true,
        },
      },
    });

    await flushPromises();

    // Switched back to plan tab
    expect(mockTab.value).toBe('plan');

    // Target satisfied leaf is expanded (not collapsed) and marked focused
    const targetCard = wrapper.find('#progress-cat-20');
    expect(targetCard.exists()).toBe(true);
    expect(targetCard.classes()).toContain('is-focused');
    expect(targetCard.classes()).not.toContain('is-collapsed');
    expect(targetCard.text()).toContain('当前定位');

    // Course details opened and target course row highlighted
    const details = targetCard.find('details.course-list');
    expect(details.attributes('open')).toBeDefined();
    const focusedRow = targetCard.find('tr.is-focused-course');
    expect(focusedRow.exists()).toBe(true);
    expect(focusedRow.text()).toContain('人机交互系统');

    // Smooth scroll triggered after next animation frame
    await vi.waitFor(() => {
      expect(scrollIntoView).toHaveBeenCalledWith({ behavior: 'smooth', block: 'start' });
    });

    // Overview shows projected credits including currently studying courses and top-level module card
    expect(wrapper.text()).toContain('含在修预计 102');
    expect(wrapper.findAll('.module-card').length).toBe(1);
    expect(wrapper.find('.module-card').text()).toContain('学科专业');

    wrapper.unmount();
  });
});
