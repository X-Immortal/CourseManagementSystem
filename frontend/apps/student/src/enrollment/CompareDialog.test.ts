import { mount } from '@vue/test-utils';
import { describe, expect, it } from 'vitest';
import CompareDialog from './CompareDialog.vue';
import type { Entry, Section } from './types';

function makeSection(overrides: Partial<Section> = {}): Section {
  return {
    id: 1,
    termId: 3,
    courseId: 10,
    code: '25000340',
    name: '人机交互系统',
    credits: 3,
    department: '软件学院',
    category: '专业核心',
    description: '',
    teacher: '张老师',
    classCode: '01',
    campus: '鼓楼校区',
    capacity: 60,
    occupied: 30,
    requiredMajor: null,
    requiredYear: null,
    opens: '2026-09-01T00:00:00Z',
    closes: '2026-09-20T00:00:00Z',
    addDeadline: null,
    dropDeadline: null,
    timeKind: 'FIXED',
    status: 'PUBLISHED',
    source: null,
    syllabus: '',
    assessment: '期末项目 + 闭卷考试',
    calendar: '',
    contentUpdatedAt: null,
    ...overrides,
  };
}

describe('CompareDialog', () => {
  const entries: Entry[] = [
    {
      section: makeSection({ id: 1, code: '25000340', campus: '鼓楼校区', teacher: '张老师' }),
      meetings: [
        {
          meetingId: 1,
          weekday: 2,
          firstPeriod: 3,
          lastPeriod: 4,
          weeks: [1, 2, 3, 4],
          room: '费彝民楼B201',
          changeId: null,
        },
      ],
      check: { addBlocks: [], dropBlocks: [], warnings: [], schedule: [] },
      attributions: [
        {
          categoryId: 20,
          categoryPath: '学科专业 / 专业核心课程',
          matchSource: 'POOL',
          recognizedCredits: 3,
          countsTowardTotal: true,
          ruleNote: '必选',
          catalogCredits: 3,
        },
      ],
    },
    {
      section: makeSection({ id: 2, code: '90213307', campus: '苏州校区', teacher: '李老师' }),
      meetings: [
        {
          meetingId: 2,
          weekday: 4,
          firstPeriod: 5,
          lastPeriod: 6,
          weeks: [1, 2, 3, 4],
          room: '天枢楼302',
          changeId: null,
        },
      ],
      check: { addBlocks: [], dropBlocks: [], warnings: [], schedule: [] },
      attributions: [],
    },
  ];

  it('highlights differing rows and filters to differences only when checked', async () => {
    const wrapper = mount(CompareDialog, {
      props: { entries, official: [], termName: '2026秋' },
    });

    const diffRows = wrapper.findAll('tbody tr.is-diff');
    expect(diffRows.length).toBeGreaterThan(0);
    expect(wrapper.text()).toContain('鼓楼校区');
    expect(wrapper.text()).toContain('苏州校区');

    const totalBefore = wrapper.findAll('tbody tr').length;
    const checkbox = wrapper.findComponent({ name: 'ElCheckbox' });
    await checkbox.vm.$emit('update:modelValue', true);

    const totalAfter = wrapper.findAll('tbody tr').length;
    expect(totalAfter).toBe(diffRows.length);
    expect(totalAfter).toBeLessThan(totalBefore);
  });

  it('switches to overlay schedule grid and emits action events', async () => {
    const wrapper = mount(CompareDialog, {
      props: { entries, official: [], termName: '2026秋' },
    });

    const modeButtons = wrapper.findAll('.cmp-mode-btn');
    await modeButtons[1]!.trigger('click');

    expect(wrapper.find('.cmp-grid').exists()).toBe(true);
    expect(wrapper.text()).toContain('方案1 · 01班');
    expect(wrapper.text()).toContain('方案2 · 01班');
  });
});
