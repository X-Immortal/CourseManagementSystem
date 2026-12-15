import type { NewCategory, NewVersion, Plan } from '@cms/shared/progress';

export function emptyCategory(): NewCategory {
  return {
    name: '',
    minCredits: 0,
    minCourses: 0,
    notes: '',
    choiceMode: 'ALL',
    minSubgroups: 0,
    requirementLevel: 'GRADUATION',
    courses: [],
    rules: [],
    children: [],
  };
}

export function versionDraft(plan: Plan | null): NewVersion {
  if (!plan)
    return {
      code: '',
      name: '',
      major: '',
      studyType: '本科',
      entryYear: new Date().getFullYear(),
      notes: '',
      minCredits: 0,
      categories: [emptyCategory()],
    };
  const { categories, pool, rules } = plan;
  const { name, major, studyType, entryYear, notes, minCredits } = plan.version;

  function branch(parentId: number | null): NewCategory[] {
    return categories
      .filter((c) => c.parentId === parentId)
      .map((c) => ({
        name: c.name,
        minCredits: c.minCredits,
        minCourses: c.minCourses,
        notes: c.notes,
        choiceMode: c.choiceMode,
        minSubgroups: c.minSubgroups,
        requirementLevel: c.requirementLevel,
        courses: pool
          .filter((p) => p.categoryId === c.id)
          .map((p) => ({
            courseId: p.courseId,
            creditOverride: p.creditOverride,
            required: p.required,
            countsTowardTotal: p.countsTowardTotal,
            ruleNote: p.ruleNote,
          })),
        rules: rules
          .filter((r) => r.categoryId === c.id)
          .map((r) => ({
            courseGroupId: r.courseGroupId,
            department: r.department,
            courseCategory: r.courseCategory,
            excludeDepartment: r.excludeDepartment,
            creditOverride: r.creditOverride,
            maxCourses: r.maxCourses,
            maxCredits: r.maxCredits,
            countsTowardTotal: r.countsTowardTotal,
            ruleNote: r.ruleNote,
          })),
        children: branch(c.id),
      }));
  }
  return {
    code: '',
    name,
    major,
    studyType,
    entryYear,
    notes,
    minCredits,
    categories: branch(null),
  };
}
