import { computed, ref, watch } from 'vue';
import { usePortal } from '@cms/shared';
import {
  progressApi,
  useProgressAction,
  useProgressQuery,
  type Grade,
  type Roster,
} from '@cms/shared/progress';

export function useGradeRoster() {
  const { api, termId, refreshContext } = usePortal();
  const client = progressApi(api);
  const sections = useProgressQuery(termId, client.sections);
  const selected = ref<number | null>(null);
  watch(sections.data, (rows) => {
    selected.value = rows?.[0]?.id ?? null;
  });
  const roster = useProgressQuery(selected, client.roster);
  const keyword = ref('');
  const students = computed(
    () =>
      roster.data.value?.filter((s) =>
        (s.studentName + s.username).includes(keyword.value.trim()),
      ) || [],
  );
  const editing = ref<Roster | null>(null);
  const grade = ref<Grade>({ score: null, gradeLabel: '', passed: true });
  const action = useProgressAction();
  watch(selected, () => {
    editing.value = null;
    keyword.value = '';
  });
  function edit(row: Roster) {
    editing.value = row;
    grade.value = { score: row.score, gradeLabel: row.gradeLabel, passed: row.passed ?? true };
    action.error.value = '';
  }
  async function save(submit: boolean) {
    const row = editing.value;
    const id = selected.value;
    if (!row || id == null) return;
    if (
      await action.perform(submit ? '成绩已提交教务复核。' : '成绩已暂存。', () =>
        client.save(id, row.studentId, grade.value, submit),
      )
    ) {
      editing.value = null;
      roster.reload();
      void refreshContext();
    }
  }
  return { sections, selected, roster, keyword, students, editing, grade, edit, save, ...action };
}
