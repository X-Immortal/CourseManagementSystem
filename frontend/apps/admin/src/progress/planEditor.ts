import type { NewCategory, NewVersion, Plan } from '@cms/shared/progress';

export function emptyCategory(): NewCategory {
  return { name: '', minCredits: 0, minCourses: 0, notes: '', courses: [], children: [] };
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
  const { categories, pool } = plan;
  const { name, major, studyType, entryYear, notes, minCredits } = plan.version;
  function branch(parentId: number | null): NewCategory[] {
    return categories
      .filter((c) => c.parentId === parentId)
      .map((c) => ({
        name: c.name,
        minCredits: c.minCredits,
        minCourses: c.minCourses,
        notes: c.notes,
        courses: pool
          .filter((p) => p.categoryId === c.id)
          .map((p) => ({
            courseId: p.courseId,
            credits: p.credits,
            required: p.required,
            ruleNote: p.ruleNote,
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
