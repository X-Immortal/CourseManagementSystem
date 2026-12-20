import { mount } from '@vue/test-utils';
import { describe, expect, it } from 'vitest';
import ScheduleGrid from './ScheduleGrid.vue';
import type { Entry, Notice, Section } from './types';

function section(overrides: Partial<Section> = {}): Section {
  return {
    id: 1,
    termId: 2,
    courseId: 10,
    code: 'HCI101',
    name: '人机交互系统',
    credits: 2,
    department: '计算机学院',
    category: '专业选修',
    description: '',
    teacher: '李老师',
    classCode: '01',
    campus: '主校区',
    capacity: 40,
    occupied: 10,
    requiredMajor: null,
    requiredYear: null,
    opens: '2026-09-01T00:00:00Z',
    closes: '2026-09-20T00:00:00Z',
    addDeadline: null,
    dropDeadline: null,
    timeKind: 'FIXED',
    status: 'PUBLISHED',
    source: 'SELF',
    syllabus: '',
    assessment: '',
    calendar: '',
    contentUpdatedAt: null,
    ...overrides,
  };
}

describe('ScheduleGrid', () => {
  const official: Entry[] = [
    {
      section: section({ id: 1, name: '人机交互系统', source: 'SELF' }),
      meetings: [
        {
          meetingId: 101,
          weekday: 1,
          firstPeriod: 1,
          lastPeriod: 2,
          weeks: [1, 2, 3, 4],
          room: '主楼201',
          changeId: 501,
        },
      ],
      check: { addBlocks: [], dropBlocks: [], warnings: [], schedule: [] },
    },
    {
      section: section({ id: 2, name: '科研实践', timeKind: 'FLEXIBLE', source: 'REQUIRED' }),
      meetings: [],
      check: { addBlocks: [], dropBlocks: [], warnings: [], schedule: [] },
    },
  ];

  const candidate: Entry = {
    section: section({ id: 3, name: '设计田野实践', source: null }),
    meetings: [
      {
        meetingId: 301,
        weekday: 3,
        firstPeriod: 5,
        lastPeriod: 6,
        weeks: [2, 3],
        room: '艺术楼105',
        changeId: null,
      },
    ],
    check: { addBlocks: [], dropBlocks: [], warnings: [], schedule: [] },
  };

  const notices: Notice[] = [
    {
      id: 501,
      sectionId: 1,
      meetingId: 101,
      name: '人机交互系统',
      kind: 'CANCEL',
      weeks: [3],
      weekday: 2,
      firstPeriod: 3,
      lastPeriod: 4,
      room: '主楼202',
      newWeekday: null,
      newFirstPeriod: null,
      newLastPeriod: null,
      newRoom: null,
      reason: '调休',
      decidedAt: '2026-09-10T08:00:00Z',
      unread: true,
    },
  ];

  it('renders official timetable, preview candidate, and non-fixed section', () => {
    const wrapper = mount(ScheduleGrid, {
      props: { official, candidate, weekCount: 4, termId: 2, notices },
    });

    expect(wrapper.text()).toContain('课表预览');
    expect(wrapper.text()).toContain('候选预览不占名额');
    expect(wrapper.text()).toContain('人机交互系统');
    expect(wrapper.text()).toContain('第 1–4 周');
    expect(wrapper.text()).toContain('设计田野实践');
    expect(wrapper.text()).toContain('无固定上课时间');
    expect(wrapper.text()).toContain('科研实践');
  });

  it('switches to specific week, shows previous/change markers, and resets on termId change', async () => {
    const wrapper = mount(ScheduleGrid, {
      props: { official, weekCount: 4, termId: 2, notices },
    });

    expect(wrapper.text()).toContain('正式课表');
    expect(wrapper.text()).not.toContain('本周停课');

    const select = wrapper.findComponent({ name: 'ElSelect' });
    await select.vm.$emit('update:modelValue', 3);

    expect(wrapper.text()).toContain('本周停课');
    expect(wrapper.text()).toContain('已变更');
    expect(wrapper.text()).not.toContain('第 1–4 周');

    await wrapper.setProps({ termId: 3 });
    expect(wrapper.text()).toContain('第 1–4 周');
    expect(wrapper.text()).not.toContain('本周停课');
  });

  it('displays odd/even badges and filters by odd/even weeks', async () => {
    const oddEvenOfficial: Entry[] = [
      {
        section: section({ id: 10, name: '单周实验课', source: 'SELF' }),
        meetings: [
          {
            meetingId: 1001,
            weekday: 2,
            firstPeriod: 3,
            lastPeriod: 4,
            weeks: [1, 3, 5, 7],
            room: '实验楼A',
            changeId: null,
          },
        ],
        check: { addBlocks: [], dropBlocks: [], warnings: [], schedule: [] },
      },
      {
        section: section({ id: 11, name: '双周讨论课', source: 'SELF' }),
        meetings: [
          {
            meetingId: 1002,
            weekday: 2,
            firstPeriod: 3,
            lastPeriod: 4,
            weeks: [2, 4, 6, 8],
            room: '讨论室B',
            changeId: null,
          },
        ],
        check: { addBlocks: [], dropBlocks: [], warnings: [], schedule: [] },
      },
    ];
    const wrapper = mount(ScheduleGrid, {
      props: { official: oddEvenOfficial, weekCount: 8, termId: 2 },
    });

    expect(wrapper.find('.parity-badge.odd').text()).toBe('单周');
    expect(wrapper.find('.parity-badge.even').text()).toBe('双周');

    const buttons = wrapper.findAll('.en-parity-btn');
    await buttons[1]!.trigger('click'); // 单周
    expect(wrapper.text()).toContain('单周实验课');
    expect(wrapper.text()).not.toContain('双周讨论课');

    await buttons[2]!.trigger('click'); // 双周
    expect(wrapper.text()).toContain('双周讨论课');
    expect(wrapper.text()).not.toContain('单周实验课');
  });

  it('shows standard period start/end times and supports week stepping buttons', async () => {
    const wrapper = mount(ScheduleGrid, {
      props: { official, weekCount: 4, termId: 2, notices },
    });

    expect(wrapper.text()).toContain('08:00');
    expect(wrapper.text()).toContain('08:50');
    expect(wrapper.text()).toContain('21:30');

    const prevBtn = wrapper.find('button[aria-label="上一周"]');
    const nextBtn = wrapper.find('button[aria-label="下一周"]');
    expect(prevBtn.attributes('disabled')).toBeDefined();

    await nextBtn.trigger('click'); // 整学期 -> 第 1 周
    await nextBtn.trigger('click'); // 第 2 周
    await nextBtn.trigger('click'); // 第 3 周（有停课变更）
    expect(wrapper.text()).toContain('本周停课');
    expect(prevBtn.attributes('disabled')).toBeUndefined();

    await prevBtn.trigger('click'); // 回到第 2 周
    expect(wrapper.text()).not.toContain('本周停课');
  });
});
