import type { Category, Plan, PoolCourse } from '@cms/shared/progress';

export interface ProgramTreeNode {
  category: Category;
  cleanedNote: string;
  courses: PoolCourse[];
  children: ProgramTreeNode[];
  totalCourses: number;
  descendantCount: number;
}

const SCRAPER_NOISE_PATTERNS = [
  /^【(主修|辅修|双学位|微专业|有修读说明\/备注|要求学分[：:][^】]*|要求门数[：:][^】]*)】$/,
  /^要求学分[：:]\s*\d+(?:\.\d+)?\s*【[^】]+】$/,
  /^(课组类型|分类节点|课程类别|最少修读门数|最少修读学分|最少完成子课组数|修读要求|备注)$/,
];

/**
 * 清洗从教务页面采集而来的冗余占位符、重复标题和表单字段名，仅保留对阅读有帮助的修读说明。
 */
export function cleanCategoryNote(
  rawNote: string | null | undefined,
  categoryName: string,
): string {
  if (!rawNote) return '';
  const normalizedName = categoryName.trim();
  const lines = rawNote
    .replace(/\r/g, '')
    .split('\n')
    .map((line) => line.replace(/\u00a0/g, ' ').trim())
    .filter((line) => {
      if (!line) return false;
      if (line === normalizedName) return false;
      if (
        (line.endsWith('...') || line.endsWith('…')) &&
        normalizedName.startsWith(line.replace(/(\.{3}|…)$/, '').trim())
      ) {
        return false;
      }
      if (SCRAPER_NOISE_PATTERNS.some((re) => re.test(line))) return false;
      return true;
    });

  return lines
    .join('\n')
    .replace(/[ \t]{2,}/g, ' ')
    .trim();
}

export function buildProgramTree(plan: Plan): ProgramTreeNode[] {
  const poolByCategory = new Map<number, PoolCourse[]>();
  for (const item of plan.pool) {
    const list = poolByCategory.get(item.categoryId);
    if (list) list.push(item);
    else poolByCategory.set(item.categoryId, [item]);
  }

  const nodeMap = new Map<number, ProgramTreeNode>();
  for (const category of plan.categories) {
    nodeMap.set(category.id, {
      category,
      cleanedNote: cleanCategoryNote(category.notes, category.name),
      courses: poolByCategory.get(category.id) ?? [],
      children: [],
      totalCourses: 0,
      descendantCount: 0,
    });
  }

  const roots: ProgramTreeNode[] = [];
  for (const category of plan.categories) {
    const node = nodeMap.get(category.id)!;
    const parent = category.parentId != null ? nodeMap.get(category.parentId) : undefined;
    if (parent) parent.children.push(node);
    else roots.push(node);
  }

  function finalize(node: ProgramTreeNode): void {
    let totalCourses = node.courses.length;
    let descendantCount = 0;
    for (const child of node.children) {
      finalize(child);
      totalCourses += child.totalCourses;
      descendantCount += 1 + child.descendantCount;
    }
    node.totalCourses = totalCourses;
    node.descendantCount = descendantCount;
  }

  for (const root of roots) finalize(root);

  // 如果存在单一根节点且名称与方案名一致、自身无直接课程和有效说明，则直接展开其子模块作为顶层展示
  if (
    roots.length === 1 &&
    roots[0]!.children.length > 0 &&
    roots[0]!.category.name.trim() === plan.version.name.trim() &&
    roots[0]!.courses.length === 0 &&
    !roots[0]!.cleanedNote
  ) {
    return roots[0]!.children;
  }

  return roots;
}

export function collectAllNodeIds(nodes: ProgramTreeNode[]): number[] {
  const ids: number[] = [];
  function walk(list: ProgramTreeNode[]) {
    for (const node of list) {
      ids.push(node.category.id);
      walk(node.children);
    }
  }
  walk(nodes);
  return ids;
}
