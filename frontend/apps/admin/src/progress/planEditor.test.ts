import { describe, expect, it } from 'vitest';
import type { Plan } from '@cms/shared/progress';
import { emptyCategory, versionDraft } from './planEditor';

function category(id: number, parentId: number | null, name: string, path: string, depth: number) {
  return {
    id,
    parentId,
    name,
    path,
    depth,
    minCredits: depth === 0 ? 30 : 2,
    minCourses: 1,
    notes: '',
    choiceMode: 'ALL' as const,
    minSubgroups: 0,
    requirementLevel: 'GRADUATION' as const,
  };
}

describe('planEditor', () => {
  it('builds a blank version draft with rule-model defaults', () => {
    const draft = versionDraft(null);
    expect(draft.code).toBe('');
    expect(draft.minCredits).toBe(0);
    expect(draft.entryYear).toBe(new Date().getFullYear());
    expect(draft.categories).toEqual([emptyCategory()]);
    expect(emptyCategory().choiceMode).toBe('ALL');
    expect(emptyCategory().rules).toEqual([]);
  });

  it('reconstructs multi-level nodes, pools, rules and selectable modes', () => {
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
          ...category(1, null, '通识课程', '通识课程', 0),
          choiceMode: 'CHOOSE_K',
          minSubgroups: 1,
        },
        category(2, 1, '体育模块', '通识课程 / 体育模块', 1),
      ],
      pool: [
        {
          courseId: 101,
          categoryId: 2,
          code: 'PE105',
          name: '体育与健康',
          catalogCredits: 0.75,
          required: false,
          creditOverride: 1,
          countsTowardTotal: true,
          ruleNote: '按认定学分计',
        },
      ],
      rules: [
        {
          id: 8,
          versionId: 10,
          categoryId: 2,
          courseGroupId: 3,
          department: '体育部',
          courseCategory: null,
          excludeDepartment: null,
          creditOverride: 1,
          maxCourses: 4,
          maxCredits: null,
          countsTowardTotal: true,
          ruleNote: '体育专项最多 4 门',
        },
      ],
      groups: [],
    };

    const draft = versionDraft(plan);
    expect(draft.code).toBe('');
    expect(draft.minCredits).toBe(150);
    expect(draft.categories).toHaveLength(1);
    const general = draft.categories[0]!;
    expect(general.choiceMode).toBe('CHOOSE_K');
    expect(general.minSubgroups).toBe(1);
    expect(general.requirementLevel).toBe('GRADUATION');
    expect(general.children).toHaveLength(1);
    expect(general.children[0]!.courses[0]).toMatchObject({
      courseId: 101,
      creditOverride: 1,
      required: false,
      countsTowardTotal: true,
    });
    expect(general.children[0]!.rules[0]).toMatchObject({
      courseGroupId: 3,
      department: '体育部',
      maxCourses: 4,
    });
  });
});
