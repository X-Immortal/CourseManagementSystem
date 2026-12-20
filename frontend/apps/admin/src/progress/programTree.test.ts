import { describe, expect, it } from 'vitest';
import type { Plan } from '@cms/shared/progress';
import { buildProgramTree, cleanCategoryNote } from './programTree';

describe('cleanCategoryNote', () => {
  it('strips scraper placeholders and duplicate category titles', () => {
    expect(cleanCategoryNote('【主修】', '2025级软件工程主修培养方案')).toBe('');
    expect(cleanCategoryNote('通识通修课程', '通识通修课程')).toBe('');
    expect(cleanCategoryNote('关键基础软件方向专业...', '关键基础软件方向专业选修课')).toBe('');
    expect(cleanCategoryNote('【要求学分：11】\r\n【有修读说明/备注】', '通识课程')).toBe('');
    expect(cleanCategoryNote('要求学分：150【主修】', '2024级历史学（强基计划）主修培养方案')).toBe(
      '',
    );
  });

  it('extracts meaningful text from NJU modal dump while removing form labels', () => {
    const raw =
      '课组类型\n\n分类节点\n\n课程类别\n\n最少修读门数\n\n最少修读学分\n\n最少完成子课组数\n\n修读要求\n\n   该模块课程立足于软件工程专业定位。\n\n备注';
    expect(cleanCategoryNote(raw, '学科专业课程')).toBe('该模块课程立足于软件工程专业定位。');
  });
});

describe('buildProgramTree', () => {
  it('unwraps redundant root wrapper matching version name', () => {
    const plan: Plan = {
      version: {
        id: 2,
        code: 'NJU-2025-SE',
        name: '2025级软件工程主修培养方案',
        major: '软件工程',
        entryYear: 2025,
        studyType: '主修',
        minCredits: 150,
        notes: '',
      },
      categories: [
        {
          id: 25,
          parentId: null,
          name: '2025级软件工程主修培养方案',
          path: '2025级软件工程主修培养方案',
          depth: 0,
          minCredits: 0,
          minCourses: 0,
          notes: '【主修】',
          choiceMode: 'ALL',
          minSubgroups: 0,
          requirementLevel: 'GRADUATION',
        },
        {
          id: 26,
          parentId: 25,
          name: '通识通修课程',
          path: '2025级软件工程主修培养方案 / 通识通修课程',
          depth: 1,
          minCredits: 0,
          minCourses: 0,
          notes: '通识通修课程',
          choiceMode: 'ALL',
          minSubgroups: 0,
          requirementLevel: 'GRADUATION',
        },
        {
          id: 27,
          parentId: 26,
          name: '通识课程',
          path: '2025级软件工程主修培养方案 / 通识通修课程 / 通识课程',
          depth: 2,
          minCredits: 11,
          minCourses: 0,
          notes: '【要求学分：11】\n【有修读说明/备注】',
          choiceMode: 'ALL',
          minSubgroups: 0,
          requirementLevel: 'GRADUATION',
        },
      ],
      pool: [],
      rules: [],
      groups: [],
    };

    const roots = buildProgramTree(plan);
    expect(roots).toHaveLength(1);
    expect(roots[0]!.category.name).toBe('通识通修课程');
    expect(roots[0]!.cleanedNote).toBe('');
    expect(roots[0]!.children).toHaveLength(1);
    expect(roots[0]!.children[0]!.category.name).toBe('通识课程');
    expect(roots[0]!.children[0]!.cleanedNote).toBe('');
  });
});
