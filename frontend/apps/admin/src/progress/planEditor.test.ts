import { describe, expect, it } from 'vitest';
import type { Plan } from '@cms/shared/progress';
import { emptyCategory, versionDraft } from './planEditor';

describe('planEditor', () => {
  it('builds a blank version draft when plan is null', () => {
    const draft = versionDraft(null);
    expect(draft.code).toBe('');
    expect(draft.name).toBe('');
    expect(draft.studyType).toBe('本科');
    expect(draft.minCredits).toBe(0);
    expect(draft.entryYear).toBe(new Date().getFullYear());
    expect(draft.categories).toEqual([emptyCategory()]);
  });

  it('reconstructs a multi-level category tree and course pools from an existing plan', () => {
    const plan: Plan = {
      version: {
        id: 10,
        code: 'CS-2025',
        name: '计算机科学与技术培养方案',
        major: '计算机科学与技术',
        entryYear: 2025,
        studyType: '本科',
        minCredits: 150,
        notes: '四年制本科',
      },
      categories: [
        {
          id: 1,
          parentId: null,
          name: '通识课程',
          path: '通识课程',
          depth: 0,
          minCredits: 30,
          minCourses: 10,
          notes: '',
        },
        {
          id: 2,
          parentId: 1,
          name: '体育模块',
          path: '通识课程 / 体育模块',
          depth: 1,
          minCredits: 2,
          minCourses: 2,
          notes: '必修体育',
        },
        {
          id: 3,
          parentId: 2,
          name: '基础体能',
          path: '通识课程 / 体育模块 / 基础体能',
          depth: 2,
          minCredits: 1,
          minCourses: 1,
          notes: '',
        },
        {
          id: 4,
          parentId: null,
          name: '专业核心',
          path: '专业核心',
          depth: 0,
          minCredits: 60,
          minCourses: 15,
          notes: '',
        },
      ],
      pool: [
        {
          courseId: 101,
          categoryId: 3,
          code: 'PE105',
          name: '体育与健康',
          catalogCredits: 0.75,
          required: true,
          credits: 1,
          ruleNote: '按认定学分计',
        },
        {
          courseId: 201,
          categoryId: 4,
          code: 'CS201',
          name: '数据结构',
          catalogCredits: 4,
          required: true,
          credits: 4,
          ruleNote: '核心必修',
        },
      ],
    };

    const draft = versionDraft(plan);
    expect(draft.code).toBe('');
    expect(draft.name).toBe('计算机科学与技术培养方案');
    expect(draft.major).toBe('计算机科学与技术');
    expect(draft.entryYear).toBe(2025);
    expect(draft.minCredits).toBe(150);
    expect(draft.categories).toHaveLength(2);

    const [general, core] = draft.categories;
    expect(general!.name).toBe('通识课程');
    expect(general!.courses).toEqual([]);
    expect(general!.children).toHaveLength(1);
    expect(general!.children[0]!.name).toBe('体育模块');
    expect(general!.children[0]!.children).toHaveLength(1);
    expect(general!.children[0]!.children[0]).toEqual({
      name: '基础体能',
      minCredits: 1,
      minCourses: 1,
      notes: '',
      courses: [
        {
          courseId: 101,
          credits: 1,
          required: true,
          ruleNote: '按认定学分计',
        },
      ],
      children: [],
    });

    expect(core).toEqual({
      name: '专业核心',
      minCredits: 60,
      minCourses: 15,
      notes: '',
      courses: [
        {
          courseId: 201,
          credits: 4,
          required: true,
          ruleNote: '核心必修',
        },
      ],
      children: [],
    });
  });
});
