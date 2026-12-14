#!/usr/bin/env node
// Builds the deterministic real-data seed loaded by compose.yaml and test-integration.sh.
// Sources: docs/requirements/research-evidence/2026-12-11/*.json (NJU ehall snapshots and public notices).
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const here = path.dirname(fileURLToPath(import.meta.url));
const root = path.resolve(here, '../../..');
const evidence = path.join(root, 'docs/requirements/research-evidence/2026-12-11');
const read = (name) => JSON.parse(fs.readFileSync(path.join(evidence, name), 'utf8'));

const se24 = read('software-engineering-2024.json');
const curricula = read('curricula-and-offerings.json');
const sectionsAutumn = read('sections-2026-autumn.json');
const groupsAndRules = read('course-groups-and-rules.json');
const metadata = read('course-metadata.json');
const observed = read('completed-courses-observed.json');
const synthetic = read('completed-courses-synthetic.json');

const sqlString = (value) =>
  value === null || value === undefined ? 'NULL' : "'" + String(value).replace(/'/g, "''") + "'";
const money = (value) => (value === null || value === undefined ? 'NULL' : Number(value).toFixed(2));
const bool = (value) => (value ? 'true' : 'false');
const sqlValues = (rows) => rows.join(',\n');
function emitInsert(table, columns, rows, chunkSize = 120) {
  let out = '';
  for (let i = 0; i < rows.length; i += chunkSize) {
    out += `INSERT INTO ${table}(${columns.join(',')}) VALUES\n`;
    out += rows.slice(i, i + chunkSize).join(',\n') + ';\n';
  }
  return out;
}
function chunkRows(rows, mapper, size = 120) {
  const out = [];
  for (let i = 0; i < rows.length; i += size) out.push(sqlValues(rows.slice(i, i + size).map(mapper)));
  return out;
}
function repeatInsert(table, columns, rows, mapper, size = 120) {
  let out = '';
  for (const chunk of chunkRows(rows, mapper, size)) {
    out += `INSERT INTO ${table}(${columns.join(',')}) VALUES\n${chunk};\n`;
  }
  return out;
}

// ---------------------------------------------------------------------------
// 1. Terms, accounts, courses and section evidence
// ---------------------------------------------------------------------------
const terms = [
  { id: 1, name: '2025—2026 第一学期', weeks: 18, startsOn: '2025-09-01', opens: '2025-08-20 09:00+08', closes: '2025-09-20 23:59+08' },
  { id: 2, name: '2025—2026 第二学期', weeks: 18, startsOn: '2026-03-02', opens: '2026-02-20 09:00+08', closes: '2026-03-20 23:59+08' },
  { id: 3, name: '2026—2027 秋季学期', weeks: 18, startsOn: '2026-09-07', opens: '__NOW_MINUS_10__', closes: '__NOW_PLUS_30__' },
];
const termBySource = new Map([
  ['2025-2026学年 第1学期', 1],
  ['2025-2026学年 第2学期', 2],
  ['2026-2027学年 第1学期', 3],
]);

const accounts = [
  { id: 1, username: 'student', name: '林初', role: 'STUDENT', major: '软件工程', year: 2024 },
  { id: 2, username: 'teacher', name: '沈清和', role: 'TEACHER', major: null, year: null },
  { id: 3, username: 'admin', name: '教务演示员', role: 'ADMIN', major: null, year: null },
  { id: 4, username: 'student2', name: '何远', role: 'STUDENT', major: '软件工程', year: 2025 },
  { id: 5, username: 'teacher2', name: '赵以宁', role: 'TEACHER', major: null, year: null },
  { id: 6, username: 'student3', name: '周叙', role: 'STUDENT', major: '历史学', year: 2024 },
  { id: 7, username: 'student4', name: '许知', role: 'STUDENT', major: '历史学', year: 2024 },
];
const passwordHash = '$2b$12$w2uypPpLnrurB.bjIHvxWef6tgrTNR3cZW0r0QejXLtiojOfg1X1W';

// Departments and credits visible in the collected snapshots (used to enrich catalog rows).
const metaByCode = new Map();
for (const row of metadata['已通过课程']) metaByCode.set(row['课程号'], row);
const deptByCode = new Map();
for (const s of sectionsAutumn['教学班']) if (s['开课单位'] && !deptByCode.has(s['课程号'])) deptByCode.set(s['课程号'], s['开课单位']);
for (const q of curricula['按课程号查询']) for (const s of q['教学班']) if (s['开课单位'] && !deptByCode.has(s['课程号'])) deptByCode.set(s['课程号'], s['开课单位']);
for (const s of curricula['按单位学期查询'][0]['教学班']) if (s['开课单位'] && !deptByCode.has(s['课程号'])) deptByCode.set(s['课程号'], s['开课单位']);

const courses = new Map(); // code -> {code,name,credits,department,category}
function addOrEnrichCourse(code, name, credits, department, category) {
  const existing = courses.get(code);
  if (!existing) {
    courses.set(code, {
      code, name: name || code, credits: Number(credits) || 0,
      department: department || deptByCode.get(code) || '未标注',
      category: category || '未标注',
    });
  } else {
    if ((!existing.name || existing.name === code) && name) existing.name = name;
    if ((!existing.department || existing.department === '未标注') && department) existing.department = department;
  }
}

for (const row of se24['课程目录']) {
  addOrEnrichCourse(row['课程号'], row['课程名'], Number(row['学分']), null, row['课程性质']);
  const c = courses.get(row['课程号']);
  if (c && c.department === '未标注'
      && ['学科基础课程', '专业核心课程', '专业选修课程', '毕业论文/设计'].includes(row['课程类别'])) {
    c.department = '软件学院';
  }
}
for (const planName of ['2025级软件工程主修培养方案', '2024级历史学主修培养方案', '2024级历史学（强基计划）主修培养方案']) {
  const plan = curricula['培养方案'].find((p) => p['方案'] === planName);
  const majorDept = planName.includes('历史') ? '历史学院' : '软件学院';
  for (const row of plan['目录']['课程']) {
    addOrEnrichCourse(row['课程号'], row['课名'] || row['课程名'], Number(row['目录学分']), null, row['课程性质']);
    const c = courses.get(row['课程号']);
    const majorGroup = ['学科基础课程', '专业核心课程', '专业选修课程', '毕业论文/设计'].includes(row['课程类别'])
      || /教学方案[AB]|专业选修课|常设课程|（第二外语）/.test(row['课组'] || '');
    if (c && c.department === '未标注' && majorGroup) c.department = majorDept;
  }
}
// The 21 observed rows carry the school's 成绩查询 category and department evidence.
for (const row of metadata['已通过课程']) {
  const code = row['课程号'];
  const query = row['成绩查询'] || {};
  const timetables = row['全校课表'] || [];
  const timetable = timetables.find((t) => t['开课单位'] !== '公共课程') || timetables[0];
  const credits = timetable ? timetable['学分'] : query['学分'];
  const department = timetable ? timetable['开课单位'] : deptByCode.get(code);
  addOrEnrichCourse(code, row['课程名'], credits, department, query['课程类别']);
  const existing = courses.get(code);
  if (existing) {
    if (credits !== undefined && credits !== null) existing.credits = Number(credits);
    if (department) existing.department = department;
    if (query['课程类别']) existing.category = query['课程类别'];
    existing.name = row['课程名'];
  }
}
for (const row of observed['已通过课程']) {
  if (!courses.has(row['课程号'])) addOrEnrichCourse(row['课程号'], row['课程名'], 0, null, '未标注');
}
for (const row of groupsAndRules['思政选择性必修课课程包']['课程']) {
  if (!courses.has(row['课程号'])) addOrEnrichCourse(row['课程号'], row['课程名'], 0, null, '思政选择性必修');
}
for (const row of metadata['DIY研读课']) {
  const timetable = (row['全校课表'] || [])[0];
  const notice = row['2026年春季DIY研读研究课程报名通知'] || {};
  addOrEnrichCourse(row['课程号'], row['课程名'], notice['学分'] ?? timetable?.['学分'] ?? 2,
    timetable?.['开课单位'] || notice['开课单位'], '通识');
  const existing = courses.get(row['课程号']);
  if (existing && notice['学分'] != null) existing.credits = Number(notice['学分']);
}

// Normalize every collected section row for the three loaded terms.
const rawSections = [];
for (const s of sectionsAutumn['教学班']) {
  const termId = termBySource.get(s['学年学期']);
  if (termId) rawSections.push({
    termId, code: s['课程号'], className: s['教学班名称'], campus: s['校区'], credits: Number(s['学分']),
    department: s['开课单位'], times: s['上课时段'] || [],
  });
}
for (const q of curricula['按课程号查询']) {
  for (const s of q['教学班']) {
    const termId = termBySource.get(s['学期']);
    if (termId) rawSections.push({
      termId, code: s['课程号'] ?? q['查询课程号'], className: s['教学班'], campus: s['校区'] || '未标注校区',
      credits: Number(s['目录学分']), department: s['开课单位'], times: s['时段'] || [],
    });
  }
}
for (const s of curricula['按单位学期查询'][0]['教学班']) {
  const termId = termBySource.get(s['学期']);
  if (termId) rawSections.push({
    termId, code: s['课程号'], className: s['教学班'], campus: s['校区'] || '未标注校区',
    credits: Number(s['目录学分']), department: s['开课单位'], times: s['时段'] || [],
  });
}

function deriveName(className) {
  let name = className.trim();
  name = name.replace(/^(苏州|鼓楼|仙林)/, '');
  name = name.replace(/(鼓楼|苏州|仙林)班$/, '');
  name = name.replace(/\d{1,3}班$/, '');
  name = name.replace(/班$/, '');
  name = name.replace(/\d+$/, '').trim();
  return name || className;
}
// Make sure every section's course exists and carries a readable name.
for (const s of rawSections) {
  if (!courses.has(s.code)) {
    const name = deriveName(s.className);
    addOrEnrichCourse(s.code, name, s.credits, s.department, '公共课程');
  }
}

function classCodeFor(s) {
  const course = courses.get(s.code);
  let suffix = '';
  if (course && s.className.startsWith(course.name)) suffix = s.className.slice(course.name.length);
  suffix = suffix.replace(/班$/, '').trim();
  if (!suffix) {
    const m = s.className.match(/(\d{1,3})班$/);
    if (m) suffix = m[1].padStart(2, '0');
    else {
      const n = s.className.match(/(\d+)$/);
      suffix = n ? n[1].padStart(2, '0') : '';
    }
  }
  if (!suffix || suffix === '班') suffix = '01';
  return suffix;
}

const seenSections = new Map();
for (const raw of rawSections) {
  raw.classCode = classCodeFor(raw);
  const key = `${raw.termId}|${raw.code}|${raw.className}`;
  const existing = seenSections.get(key);
  if (!existing || (!existing.times.length && raw.times.length)) {
    raw.times = [...new Set(raw.times || [])];
    seenSections.set(key, raw);
  }
}
let sectionDrafts = [...seenSections.values()];
// Guard against collisions introduced by normalization.
const sectionKeys = new Set();
for (const s of sectionDrafts) {
  let base = s.classCode;
  let code = base;
  let n = 1;
  while (sectionKeys.has(`${s.termId}|${s.code}|${code}`)) code = `${base}-${++n}`;
  s.classCode = code;
  sectionKeys.add(`${s.termId}|${s.code}|${code}`);
}
const weekdayMap = { 一: 1, 二: 2, 三: 3, 四: 4, 五: 5, 六: 6, 日: 7, 天: 7 };
function parseWeeks(text) {
  const weeks = new Set();
  const re = /(\d+)(?:\s*[-—~]\s*(\d+))?\s*周(?:\s*[（(]?\s*(单|双)\s*[）)]?)?/g;
  let m;
  while ((m = re.exec(text))) {
    const from = Number(m[1]);
    const to = Number(m[2] || m[1]);
    const parity = m[3];
    for (let w = from; w <= to && w <= 32; w++) {
      if (parity === '单' && w % 2 === 0) continue;
      if (parity === '双' && w % 2 === 1) continue;
      if (w >= 1) weeks.add(w);
    }
  }
  return [...weeks].sort((a, b) => a - b);
}
function parseTimes(times) {
  const meetings = [];
  for (const raw of times) {
    const parts = String(raw).split(/,\s*(?=周[一二三四五六日天])/);
    for (const part of parts) {
      const m = part.trim().match(/^周([一二三四五六日天])\s*(\d+)(?:\s*[-—]\s*(\d+))?节\s*(.*)$/);
      if (!m) continue;
      const weeks = parseWeeks(m[4]);
      if (!weeks.length) continue;
      const first = Number(m[2]);
      const last = Number(m[3] || m[2]);
      if (last < first || last > 12 || first < 1) continue;
      meetings.push({ weekday: weekdayMap[m[1]], first, last, weeks, room: '地点待公布' });
    }
  }
  return meetings;
}
for (const s of sectionDrafts) {
  s.meetings = parseTimes(s.times);
  s.timeKind = s.meetings.length ? 'FIXED' : (s.times.some((t) => /自由时间/.test(t)) ? 'FLEXIBLE' : 'UNSCHEDULED');
  s.teacherId = /软件|智能软件/.test(s.department || '') ? 2 : 5;
}

// ---------------------------------------------------------------------------
// 2. Plans, requirement nodes, course pools and matching rules
// ---------------------------------------------------------------------------
const versions = [
  { id: 1, code: 'SE-2024', name: '2024级软件工程主修培养方案', major: '软件工程', entryYear: 2024, studyType: '主修', minCredits: 150, notes: '真实数据基线：软件工程 2024 级普通主修，95 门目录。' },
  { id: 2, code: 'SE-2025', name: '2025级软件工程主修培养方案', major: '软件工程', entryYear: 2025, studyType: '主修', minCredits: 150, notes: '真实数据基线：学科基础 A/B 二选一；专业核心毕业要求 29 分与保研建议 48 分。总学分按同专业 150 分口径。' },
  { id: 3, code: 'HIST-2024', name: '2024级历史学主修培养方案', major: '历史学', entryYear: 2024, studyType: '主修', minCredits: 150, notes: '真实数据基线：历史学 2024 级普通主修，含与思政选择性必修课程包重叠的专业课。' },
  { id: 4, code: 'HIST-QJ-2024', name: '2024级历史学（强基计划）主修培养方案', major: '历史学', entryYear: 2024, studyType: '强基计划', minCredits: 150, notes: '真实数据基线：历史学 2024 级强基计划，第二外语四选一。' },
];
const versionById = new Map(versions.map((v) => [v.id, v]));
const categories = [];
let nextCategoryId = 1;
const pools = [];
const rules = [];
let nextRuleId = 1;

function newCategory(versionId, parentId, data) {
  const c = {
    id: nextCategoryId++, versionId, parentId,
    name: data.name,
    minCredits: Number(data.minCredits || 0),
    minCourses: Number(data.minCourses || 0),
    notes: data.notes || '',
    choiceMode: data.choiceMode || 'ALL',
    minSubgroups: Number(data.minSubgroups || 0),
    requirementLevel: data.requirementLevel || 'GRADUATION',
  };
  categories.push(c);
  return c;
}
const PLACEHOLDER_COURSES = new Set(['00000150']);
function attachPool(category, code, opts = {}) {
  if (PLACEHOLDER_COURSES.has(code)) return null;
  const course = courses.get(code);
  if (!course) throw new Error(`Missing course ${code}`);
  const entry = {
    id: null, versionId: category.versionId, categoryId: category.id, code,
    courseId: course.id,
    required: !!opts.required,
    creditOverride: opts.creditOverride ?? null,
    countsTowardTotal: opts.countsTowardTotal !== false,
    ruleNote: opts.ruleNote || '按培养方案课程目录认定',
  };
  pools.push(entry);
  return entry;
}
function addRule(category, data) {
  const r = {
    id: nextRuleId++, versionId: category.versionId, categoryId: category.id,
    courseGroupId: data.courseGroupId ?? null,
    department: data.department ?? null,
    courseCategory: data.courseCategory ?? null,
    excludeDepartment: data.excludeDepartment ?? null,
    creditOverride: data.creditOverride ?? null,
    maxCourses: data.maxCourses ?? null,
    maxCredits: data.maxCredits ?? null,
    countsTowardTotal: data.countsTowardTotal !== false,
    ruleNote: data.ruleNote || '',
  };
  rules.push(r);
  return r;
}
function requirementText(text) {
  const credits = text.match(/要求学分[：:]\s*(\d+(?:\.\d+)?)/);
  const courses = text.match(/要求门数[：:]\s*(\d+)/);
  const choice = text.match(/(\d+)\s*选\s*(\d+)/);
  return {
    minCredits: credits ? Number(credits[1]) : 0,
    minCourses: courses ? Number(courses[1]) : 0,
    choiceMode: choice ? 'CHOOSE_K' : 'ALL',
    minSubgroups: choice ? Number(choice[2]) : 0,
  };
}

// Course groups: shared packages from official notices (course membership only where evidenced).
const groupDefs = [
  { code: 'SIZHENG-2025', name: '思政选择性必修课程包', description: '2025 版官方附件 86 门课程；毕业前至少修读 1 门。来源：https://jw.nju.edu.cn/_upload/article/files/66/35/fdd1202a4a0bb58ca2f23b5b1c9a/863f8a0d-90bc-4d9d-a59a-cf5ae31c3700.pdf', codes: groupsAndRules['思政选择性必修课课程包']['课程'].map((x) => x['课程号']) },
  { code: 'LABOR-EDU', name: '劳动教育课程包', description: '大学生劳动教育（理论部分）与实践；来源：2026 年秋季老生教务通知。', codes: ['00372480A', '00372480B'] },
  { code: 'YUEDU-DIY-2025', name: '悦读经典 DIY 研读课包', description: '修读并通过 1 门 DIY 研读课即视同达到悦读要求，课程自身学分计入总学分，不额外增加项目学分。', codes: ['00523200', '00512940'] },
];
const yueduUnits = ['文学与艺术', '历史与文明', '哲学与宗教', '经济与社会', '自然与生命', '全球化与领导力'];
const yueduKnown = [
  [], [], ['00430070'], ['00440060'], ['00450030'], [],
];
for (let i = 0; i < 6; i++) {
  groupDefs.push({
    code: `YUEDU-U${i + 1}`, name: `悦读经典·${yueduUnits[i]}`,
    description: '2025 级“悦读经典计划”六大知识单元；当前快照可确认的成员来自已通过与课表证据。',
    codes: yueduKnown[i],
  });
}
for (const g of groupDefs) { g.id = groupDefs.indexOf(g) + 1; }
const groupByCode = new Map(groupDefs.map((g) => [g.code, g]));

function addYuedu(parentCategory) {
  const parent = newCategory(parentCategory.versionId, parentCategory.id, {
    name: '悦读经典计划', choiceMode: 'CHOOSE_K', minSubgroups: 1,
    notes: '2025 版：六大知识单元中任选三个单元各 1 门（经典导读），或修读 1 门 DIY 研读课。经典导读认定后获 1 个项目学分；DIY 只计课程自身学分。',
  });
  const classic = newCategory(parent.versionId, parent.id, {
    name: '经典导读（三个不同单元）', choiceMode: 'CHOOSE_K', minSubgroups: 3,
    minCredits: 1, notes: '至少完成 3 个不同知识单元，每单元 1 门且及格，经认定获 1 个“悦读经典计划”项目学分。',
  });
  attachPool(classic, '00300001', { ruleNote: '悦读经典计划项目学分（认定后记载 1 学分）' });
  for (let i = 0; i < 6; i++) {
    const unit = newCategory(parent.versionId, classic.id, {
      name: yueduUnits[i], minCourses: 1, notes: '该知识单元至少通过 1 门（同一单元多选只计 1 门）。',
    });
    addRule(unit, { courseGroupId: groupByCode.get(`YUEDU-U${i + 1}`).id, ruleNote: `悦读经典·${yueduUnits[i]}单元` });
  }
  const diy = newCategory(parent.versionId, parent.id, {
    name: 'DIY 研读', minCourses: 1, notes: '修读并通过 1 门 DIY 研读课即满足悦读要求；课程自身学分正常计入，不额外叠加悦读项目学分。',
  });
  addRule(diy, { courseGroupId: groupByCode.get('YUEDU-DIY-2025').id, ruleNote: '悦读经典 DIY 研读课：满足条件，不额外加分' });
  return parent;
}

// 2.1 2024 SE: from the detailed 2024 plan file (15 categories, 95 catalog rows).
const se24ByName = new Map();
{
  const version = versions[0];
  const planName = se24['方案名称'];
  const data = new Map();
  for (const raw of se24['分类']) {
    const notes = [raw['修读要求'], raw['备注']].filter(Boolean).join('\n');
    const c = newCategory(version.id, null, {
      name: raw['名称'], minCredits: raw['要求学分'] ?? 0, minCourses: raw['要求门数'] ?? 0, notes,
    });
    data.set(raw['名称'], { cat: c, parentName: raw['上级'] });
    se24ByName.set(raw['名称'], c);
  }
  for (const { cat, parentName } of data.values()) {
    if (parentName && parentName !== planName) cat.parentId = se24ByName.get(parentName).id;
  }
  // Attach catalog rows to the most specific requirement node: 课组名 first, then 课程类别.
  for (const row of se24['课程目录']) {
    const target = se24ByName.get(row['课组名']) || se24ByName.get(row['课程类别']);
    if (!target) continue;
    attachPool(target, row['课程号'], {
      ruleNote: `按 2024 级培养方案目录认定${row['课组名'] ? ' · ' + row['课组名'] : ''}`,
    });
  }
  // Required flags: a node whose whole catalog pool is required by credits and courses.
  for (const [, { cat }] of data) {
    const own = pools.filter((p) => p.categoryId === cat.id);
    if (!own.length) continue;
    const sum = own.reduce((n, p) => n + courses.get(p.code).credits, 0);
    const allRequired = cat.minCredits > 0 && Math.abs(sum - cat.minCredits) < 0.001
      && (cat.minCourses === 0 || cat.minCourses === own.length);
    if (allRequired) for (const p of own) p.required = true;
  }
  addRule(se24ByName.get('体育课'), { department: '体育部', creditOverride: 1, maxCourses: 4, ruleNote: '体育专项课：目录 0.75 学分按 1.00 学分认定，最多计 4 门' });
  addRule(se24ByName.get('英语课'), { department: '大学外语部', ruleNote: '大学外语部英语课程按开课单位匹配' });
  addRule(se24ByName.get('通识课程'), { courseCategory: '通识', ruleNote: '通识课程按成绩查询课程类别自动匹配' });
  addRule(se24ByName.get('通识课程'), { courseGroupId: groupByCode.get('LABOR-EDU').id, ruleNote: '劳动教育课程包' });
  addRule(se24ByName.get('公共选修课程'), { courseCategory: '公共选修', ruleNote: '公共选修课程按课程类别匹配' });
  addYuedu(se24ByName.get('通识课程'));
  if (se24ByName.has('专业核心课程')) se24ByName.get('专业核心课程').notes += '\n专业核心课程为专业必修。';
}

// 2.2 Structure-based plans (2025 SE, 2024 history ordinary and strong foundation).
function buildStructurePlan(version, planName, extra) {
  const plan = curricula['培养方案'].find((p) => p['方案'] === planName);
  const byName = new Map();
  const provisional = [];
  for (const node of plan['结构']) {
    const req = requirementText(node['页面文字'] || '');
    const c = newCategory(version.id, null, {
      name: node['节点'], minCredits: req.minCredits, minCourses: req.minCourses,
      choiceMode: req.choiceMode, minSubgroups: req.minSubgroups,
      notes: (node['页面文字'] || '').replace(/^[^\n]*\n\n?/, '').trim(),
    });
    byName.set(c.name, c);
    provisional.push({ cat: c, parentName: node['父节点'] });
  }
  for (const { cat, parentName } of provisional) {
    if (parentName && byName.has(parentName)) cat.parentId = byName.get(parentName).id;
  }
  for (const [nodeName, description] of Object.entries(plan['节点说明'] || {})) {
    if (byName.has(nodeName)) byName.get(nodeName).notes = description.trim();
  }
  for (const row of plan['目录']['课程']) {
    const target = byName.get(row['课组']) || byName.get(row['课程类别']);
    if (!target) continue;
    attachPool(target, row['课程号'], { ruleNote: `按培养方案目录认定${row['课组'] ? ' · ' + row['课组'] : ''}` });
  }
  for (const [, cat] of byName) {
    const own = pools.filter((p) => p.categoryId === cat.id);
    if (!own.length || cat.minCredits <= 0) continue;
    const sum = own.reduce((n, p) => n + courses.get(p.code).credits, 0);
    const allRequired = Math.abs(sum - cat.minCredits) < 0.001
      && (cat.minCourses === 0 || cat.minCourses === own.length);
    if (allRequired) for (const p of own) p.required = true;
  }
  if (extra) extra(byName);
  return { byName, plan };
}

// 2025 SE.
{
  const version = versions[1];
  const { byName } = buildStructurePlan(version, '2025级软件工程主修培养方案', (cats) => {
    for (const c of cats.values()) {
      if (c.name === '学科基础课程') {
        c.choiceMode = 'CHOOSE_K'; c.minSubgroups = Math.max(c.minSubgroups, 1);
        c.notes = '学科基础课程：教学方案 A 与教学方案 B 二选一。';
      }
    }
    // Separate advisory goal for 保研 from the graduation requirement node.
    const core = cats.get('专业核心课程');
    const advisory = newCategory(version.id, core.id, {
      name: '保研建议（专业核心课程 48 学分）', minCredits: 48, requirementLevel: 'ADVISORY',
      notes: '计划保研的同学建议修完全部专业核心课程 48 学分；仅作为附加参考目标，不参与毕业达标与欠费统计。',
    });
    const coreRows = curricula['培养方案'].find((p) => p['方案'] === '2025级软件工程主修培养方案')['目录']['课程']
      .filter((r) => r['课组'] === '专业核心课程');
    for (const r of coreRows) attachPool(advisory, r['课程号'], { ruleNote: '专业核心课程保研建议（仅参考）' });
    cats.set(advisory.name, advisory);
    addRule(cats.get('通识课程'), { courseCategory: '通识', ruleNote: '通识课程按成绩查询课程类别自动匹配' });
    addRule(cats.get('通识课程'), { courseGroupId: groupByCode.get('LABOR-EDU').id, ruleNote: '劳动教育课程包' });
    addRule(cats.get('跨专业选修课程'), { excludeDepartment: '软件学院', ruleNote: '非软件学院开设课程可作跨专业选修' });
    addRule(cats.get('公共选修课程'), { courseCategory: '公共选修', ruleNote: '公共选修课程按课程类别匹配' });
    addYuedu(cats.get('通识课程'));
  });
  // The 2025 plan tree has no explicit public-elective node? It does: 公共选修课程.
  void byName;
}

// 2024 history ordinary and strong foundation.
for (const [version, planName] of [
  [versions[2], '2024级历史学主修培养方案'],
  [versions[3], '2024级历史学（强基计划）主修培养方案'],
]) {
  buildStructurePlan(version, planName, (cats) => {
    const si = cats.get('思政课');
    if (si) {
      const pack = newCategory(version.id, si.id, {
        name: '思政选择性必修课程包', minCourses: 1,
        notes: '官方附件中的 86 门思政选择性必修课程；毕业前至少通过 1 门。',
      });
      addRule(pack, { courseGroupId: groupByCode.get('SIZHENG-2025').id, ruleNote: '思政选择性必修课程包（86 门）' });
      cats.set(pack.name, pack);
    }
    if (cats.has('通识课程')) addRule(cats.get('通识课程'), { courseCategory: '通识', ruleNote: '通识课程按成绩查询课程类别自动匹配' });
    if (cats.has('公共选修课程')) addRule(cats.get('公共选修课程'), { courseCategory: '公共选修', ruleNote: '公共选修课程按课程类别匹配' });
    const second = cats.get('第二外语');
    if (second) {
      second.choiceMode = 'CHOOSE_K'; second.minSubgroups = 1;
      second.notes = '第二外语四选一：法语、日语、德语、拉丁语。';
      for (const c of cats.values()) {
        if (c.parentId !== second.id) continue;
        const own = pools.filter((p) => p.categoryId === c.id);
        if (!own.length) continue;
        c.minCourses = own.length;
        c.minCredits = own.reduce((n, p) => n + courses.get(p.code).credits, 0);
        for (const p of own) p.required = true;
      }
    }
  });
}

// Fill in category paths now (used for snapshots and plan docs).
{
  // A node that also exposes a dynamic rule is satisfied by any matching course; its explicit
  // catalog rows are options, not a fixed "must take this exact course number" list.
  for (const r of rules) {
    for (const p of pools) if (p.categoryId === r.categoryId) p.required = false;
  }
  const byId = new Map(categories.map((c) => [c.id, c]));
  for (const c of categories) {
    if (c.path) continue;
    const names = [];
    let cursor = c;
    while (cursor) { names.unshift(cursor.name); cursor = byId.get(cursor.parentId); }
    c.path = names.join(' / ');
    c.depth = names.length - 1;
  }
}

// Courses get ids now (all catalog, group-only and section-only entries are present).
const courseList = [...courses.values()].sort((a, b) => a.code.localeCompare(b.code));
courseList.forEach((c, i) => { c.id = i + 1; courses.set(c.code, c); });
for (const p of pools) p.courseId = courses.get(p.code).id;
for (const g of groupDefs) g.courseIds = g.codes.map((code) => courses.get(code).id);

// ---------------------------------------------------------------------------
// 3. Seeded confirmed results for the four demo students
// ---------------------------------------------------------------------------
const planByVersion = new Map(versions.map((v) => [v.id, v]));
function newResultDraft(studentId, termId, code, planVersion) {
  const course = courses.get(code);
  if (!course) throw new Error(`Result course missing: ${code}`);
  return { studentId, termId, code, course, planVersion };
}
const resultDrafts = [];
for (const row of observed['已通过课程']) resultDrafts.push(newResultDraft(1, 1, row['课程号'], 1));
for (const code of ['25000060', '25000310', '25000530', '25000630A', '25000700']) resultDrafts.push(newResultDraft(4, 1, code, 2));
resultDrafts.push(newResultDraft(6, 1, '02000100D', 3));

function structuralMatches(planVersion, course) {
  const vcats = categories.filter((c) => c.versionId === planVersion).sort((a, b) => a.depth - b.depth || a.id - b.id);
  const unitMembers = new Map(groupDefs.map((g) => [g.id, new Set(g.courseIds)]));
  const hits = [];
  for (const cat of vcats) {
    const pool = pools.find((p) => p.categoryId === cat.id && p.courseId === course.id);
    if (pool) {
      hits.push({
        categoryId: cat.id, categoryPath: cat.path, source: 'POOL',
        recognized: pool.creditOverride ?? course.credits, counts: pool.countsTowardTotal, ruleNote: pool.ruleNote,
      });
      continue;
    }
    const rs = rules.filter((r) => r.categoryId === cat.id).sort((a, b) => a.id - b.id);
    for (const r of rs) {
      if (r.courseGroupId != null && !unitMembers.get(r.courseGroupId)?.has(course.id)) continue;
      if (r.department != null && r.department !== course.department) continue;
      if (r.courseCategory != null && r.courseCategory !== course.category) continue;
      if (r.excludeDepartment != null && r.excludeDepartment === course.department) continue;
      hits.push({
        categoryId: cat.id, categoryPath: cat.path, source: 'RULE',
        recognized: r.creditOverride ?? course.credits, counts: r.countsTowardTotal, ruleNote: r.ruleNote,
      });
      break;
    }
  }
  return hits;
}

const resultRows = [];
const snapshotDrafts = [];
let nextResultId = 1;
for (const draft of resultDrafts) {
  const id = nextResultId++;
  const version = versionByVersion(draft.planVersion);
  const term = terms.find((t) => t.id === draft.termId);
  const hits = structuralMatches(draft.planVersion, draft.course);
  const first = hits[0];
  const unmatchedNote = '当前培养方案缺少对应规则，需教务核实或人工认定';
  const confirmedAt = draft.termId === 1 ? '2026-01-20 10:00+08' : '2026-07-01 10:00+08';
  resultRows.push({
    id, studentId: draft.studentId, termId: draft.termId, courseId: draft.course.id,
    status: 'CONFIRMED', score: null, gradeLabel: '通过', passed: true,
    code: draft.course.code, name: draft.course.name, termName: term.name,
    catalogCredits: draft.course.credits, versionId: version.id, versionCode: version.code,
    categoryId: first?.categoryId ?? null, categoryPath: first?.categoryPath ?? null,
    recognizedCredits: first?.recognized ?? null, ruleNote: first?.ruleNote ?? null,
    pendingReason: first ? null : unmatchedNote, confirmedAt,
  });
  if (!hits.length) {
    snapshotDrafts.push({
      resultId: id, versionId: version.id, versionCode: version.code, categoryId: null,
      categoryPath: null, matchSource: 'UNMATCHED', recognizedCredits: null,
      countsTowardTotal: false, ruleNote: unmatchedNote,
    });
  } else {
    for (const hit of hits) {
      snapshotDrafts.push({
        resultId: id, versionId: version.id, versionCode: version.code,
        categoryId: hit.categoryId, categoryPath: hit.categoryPath, matchSource: hit.source,
        recognizedCredits: hit.recognized, countsTowardTotal: hit.counts, ruleNote: hit.ruleNote,
      });
    }
  }
}
function versionByVersion(id) { return versionById.get(id); }

// ---------------------------------------------------------------------------
// 4. Sections, the assigned in-progress section, and SQL output
// ---------------------------------------------------------------------------
const sectionRows = [];
let nextSectionId = 1;
for (const s of sectionDrafts) {
  s.id = nextSectionId++;
  s.courseId = courses.get(s.code).id;
  sectionRows.push(s);
}
const assigned = sectionRows.find((s) => s.termId === 3 && s.code === '25000340' && /鼓楼/.test(s.campus) && s.classCode === '01')
  || sectionRows.find((s) => s.termId === 3 && s.code === '25000340' && /鼓楼/.test(s.campus));
if (!assigned) throw new Error('Missing 河南楼 人机交互系统01班 for demo assigned enrollment');
for (const r of resultRows) {
  if (r.studentId === 1 && r.code === '25000340') throw new Error('Observed student unexpectedly has 25000340');
}

let sql = '';
sql += '-- Generated by deploy/postgres/seed/generate.mjs from docs/requirements/research-evidence/2026-12-11.\n';
sql += '-- Do not edit by hand: regenerate with `node deploy/postgres/seed/generate.mjs`.\n';
sql += '\\set ON_ERROR_STOP on\n\n';
sql += '-- demo accounts (bcrypt hash of CourseDemo2026!)\n';
sql += repeatInsert('app_user', ['id', 'username', 'password_hash', 'display_name', 'role', 'major', 'entry_year'], accounts,
  (a) => `(${a.id},${sqlString(a.username)},${sqlString(passwordHash)},${sqlString(a.name)},${sqlString(a.role)},${sqlString(a.major)},${a.year ?? 'NULL'})`);
sql += '\n-- terms\n';
sql += repeatInsert('term', ['id', 'name', 'week_count', 'starts_on', 'enrollment_opens', 'enrollment_closes'], terms,
  (t) => `(${t.id},${sqlString(t.name)},${t.weeks},${sqlString(t.startsOn)},${t.opens === '__NOW_MINUS_10__' ? "now()-interval '10 days'" : sqlString(t.opens)},${t.closes === '__NOW_PLUS_30__' ? "now()+interval '30 days'" : sqlString(t.closes)})`);
sql += '\n-- courses (real codes, names, credits, departments and categories where evidenced)\n';
sql += repeatInsert('course', ['id', 'code', 'name', 'credits', 'department', 'category', 'description'], courseList,
  (c) => `(${c.id},${sqlString(c.code)},${sqlString(c.name)},${money(c.credits)},${sqlString(c.department)},${sqlString(c.category)},'')`);
sql += '\n-- program versions\n';
sql += repeatInsert('program_version', ['id', 'code', 'name', 'major', 'entry_year', 'study_type', 'min_credits', 'notes'], versions,
  (v) => `(${v.id},${sqlString(v.code)},${sqlString(v.name)},${sqlString(v.major)},${v.entryYear},${sqlString(v.studyType)},${money(v.minCredits)},${sqlString(v.notes)})`);
sql += '\n-- requirement tree\n';
for (const c of [...categories].sort((a, b) => a.depth - b.depth || a.id - b.id)) {
  sql += `INSERT INTO program_category(id,version_id,parent_id,name,min_credits,min_courses,notes,choice_mode,min_subgroups,requirement_level) VALUES(${c.id},${c.versionId},${c.parentId ?? 'NULL'},${sqlString(c.name)},${money(c.minCredits)},${c.minCourses},${sqlString(c.notes)},${sqlString(c.choiceMode)},${c.minSubgroups},${sqlString(c.requirementLevel)});\n`;
}
sql += '\n-- shared course groups\n';
sql += repeatInsert('course_group', ['id', 'code', 'name', 'description'], groupDefs,
  (g) => `(${g.id},${sqlString(g.code)},${sqlString(g.name)},${sqlString(g.description)})`);
sql += '\n-- course group members\n';
sql += repeatInsert('course_group_member', ['group_id', 'course_id'],
  groupDefs.flatMap((g) => g.courseIds.map((id) => ({ groupId: g.id, courseId: id }))),
  (m) => `(${m.groupId},${m.courseId})`);
sql += '\n-- explicit pool memberships (a course may appear in multiple requirement nodes)\n';
sql += repeatInsert('program_pool', ['version_id', 'category_id', 'course_id', 'required', 'credit_override', 'counts_toward_total', 'rule_note'], pools,
  (p) => `(${p.versionId},${p.categoryId},${p.courseId},${bool(p.required)},${money(p.creditOverride)},${bool(p.countsTowardTotal)},${sqlString(p.ruleNote)})`);
sql += '\n-- dynamic match rules\n';
sql += repeatInsert('program_match_rule', ['id', 'version_id', 'category_id', 'course_group_id', 'department', 'course_category', 'exclude_department', 'credit_override', 'max_courses', 'max_credits', 'counts_toward_total', 'rule_note'], rules,
  (r) => `(${r.id},${r.versionId},${r.categoryId},${r.courseGroupId ?? 'NULL'},${sqlString(r.department)},${sqlString(r.courseCategory)},${sqlString(r.excludeDepartment)},${money(r.creditOverride)},${r.maxCourses ?? 'NULL'},${money(r.maxCredits)},${bool(r.countsTowardTotal)},${sqlString(r.ruleNote)})`);
sql += '\n-- student program bindings\n';
sql += repeatInsert('student_program', ['student_id', 'version_id'],
  [{ studentId: 1, versionId: 1 }, { studentId: 4, versionId: 2 }, { studentId: 6, versionId: 3 }, { studentId: 7, versionId: 4 }],
  (b) => `(${b.studentId},${b.versionId})`);
sql += '\n-- real offerings for 2025—2026 第一学期, 2025—2026 第二学期 and 2026—2027 秋季学期\n';
sql += repeatInsert('section', ['id', 'course_id', 'term_id', 'teacher_id', 'class_code', 'campus', 'capacity', 'time_kind', 'status', 'syllabus', 'assessment', 'calendar'], sectionRows,
  (s) => `(${s.id},${s.courseId},${s.termId},${s.teacherId},${sqlString(s.classCode)},${sqlString(s.campus)},50,${sqlString(s.timeKind)},'PUBLISHED','','','')`);
sql += '\n-- seeded meeting rows (only where the evidence kept a usable standard time text)\n';
const meetingRows = [];
for (const s of sectionRows) {
  for (const m of s.meetings) {
    meetingRows.push(`(${s.id},${m.weekday},${m.first},${m.last},ARRAY[${m.weeks.join(',')}],${sqlString(m.room)})`);
  }
}
for (let i = 0; i < meetingRows.length; i += 120) {
  sql += `INSERT INTO meeting(section_id,weekday,first_period,last_period,weeks,room) VALUES\n${meetingRows.slice(i, i + 120).join(',\n')};\n`;
}
sql += '\n-- demo student currently assigned to 2026 autumn 人机交互系统01班 (鼓楼)\n';
sql += `INSERT INTO enrollment(student_id,section_id,source) VALUES(1,${assigned.id},'ASSIGNED');\n`;
sql += '\n-- confirmed historical results (real course records from the observed and synthetic samples)\n';
for (let i = 0; i < resultRows.length; i += 100) {
  const chunk = resultRows.slice(i, i + 100);
  sql += 'INSERT INTO course_result(id,student_id,term_id,course_id,status,score,grade_label,passed,course_code,course_name,term_name,catalog_credits,version_id,version_code,category_id,category_path,recognized_credits,rule_note,pending_reason,confirmed_by,confirmed_name,confirmed_at) VALUES\n';
  sql += chunk.map((r) => `(${r.id},${r.studentId},${r.termId},${r.courseId},'CONFIRMED',NULL,${sqlString(r.gradeLabel)},true,${sqlString(r.code)},${sqlString(r.name)},${sqlString(r.termName)},${money(r.catalogCredits)},${r.versionId},${sqlString(r.versionCode)},${r.categoryId ?? 'NULL'},${sqlString(r.categoryPath)},${money(r.recognizedCredits)},${sqlString(r.ruleNote)},${sqlString(r.pendingReason)},3,${sqlString(accounts[2].name)},${sqlString(r.confirmedAt)}::timestamptz)`).join(',\n') + ';\n';
}
sql += '\n-- immutable recognition snapshots (all requirement nodes hit at confirmation time)\n';
for (let i = 0; i < snapshotDrafts.length; i += 100) {
  const chunk = snapshotDrafts.slice(i, i + 100);
  sql += 'INSERT INTO result_recognition_snapshot(result_id,version_id,version_code,category_id,category_path,match_source,recognized_credits,counts_toward_total,rule_note) VALUES\n';
  sql += chunk.map((s) => `(${s.resultId},${s.versionId},${sqlString(s.versionCode)},${s.categoryId ?? 'NULL'},${sqlString(s.categoryPath)},${sqlString(s.matchSource)},${money(s.recognizedCredits)},${bool(s.countsTowardTotal)},${sqlString(s.ruleNote)})`).join(',\n') + ';\n';
}
sql += '\n-- keep identity sequences ahead of explicit seed ids\n';
for (const [table, idCol] of [['app_user', 'id'], ['term', 'id'], ['course', 'id'], ['program_version', 'id'], ['program_category', 'id'], ['course_group', 'id'], ['program_match_rule', 'id'], ['section', 'id'], ['course_result', 'id'], ['result_recognition_snapshot', 'id']]) {
  sql += `SELECT setval(pg_get_serial_sequence('${table}','${idCol}'), coalesce((SELECT max(${idCol}) FROM ${table}),0)+1, false);\n`;
}
sql += '\nANALYZE;\n';

const outDir = path.join(root, 'deploy/postgres/seed');
fs.mkdirSync(outDir, { recursive: true });
const outFile = path.join(outDir, 'seed.sql');
fs.mkdirSync(outDir, { recursive: true });
fs.writeFileSync(outFile, sql, 'utf8');

console.log(JSON.stringify({
  courses: courseList.length, sections: sectionRows.length, meetings: meetingRows.length,
  categories: categories.length, pool: pools.length, rules: rules.length,
  groups: groupDefs.length, groupMembers: groupDefs.reduce((n, g) => n + g.courseIds.length, 0),
  results: resultRows.length, snapshots: snapshotDrafts.length, terms: terms.length,
  students: 4, seedBytes: Buffer.byteLength(sql),
}, null, 2));
