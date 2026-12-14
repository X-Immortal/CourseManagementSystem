/* global document, window */
import { URL } from 'node:url';
import assert from 'node:assert/strict';
import { mkdir } from 'node:fs/promises';
import { join } from 'node:path';
import process from 'node:process';
import { chromium } from 'playwright';

const base = process.env.PORTAL_URL || 'http://127.0.0.1:8170';
const screenshots = process.env.PORTAL_SCREENSHOTS;
const browser = await chromium.launch();
const context = await browser.newContext({
  locale: 'zh-CN',
  viewport: { width: 1440, height: 960 },
});
const failures = [];
const pages = {};

async function capture(page, name) {
  if (screenshots) {
    await mkdir(screenshots, { recursive: true });
    await page.screenshot({ path: join(screenshots, name + '.png') });
  }
}

async function login(role, label, home) {
  const page = await context.newPage();
  pages[role] = page;
  page.on('pageerror', (e) => failures.push(e.message));
  page.on('response', (res) => {
    if (
      res.url().includes('/api/') &&
      res.status() >= 400 &&
      !(res.status() === 401 && res.url().endsWith('/refresh'))
    ) {
      failures.push(res.status() + ' ' + res.url());
    }
  });
  await page.goto(base + '/' + role + '/');
  await page.getByRole('button', { name: '填入样例' }).click();
  await page.getByRole('button', { name: '登录' + label }).click();
  await page.waitForURL(
    (url) => url.pathname.endsWith(home) && url.searchParams.get('termId') === '3',
  );
  return page;
}

async function openPage(page, name) {
  await page.locator('nav.sections').getByRole('link', { name, exact: true }).click();
}

async function selectOption(page, label, optionName) {
  await page
    .locator('.el-select__wrapper')
    .filter({ has: page.getByRole('combobox', { name: label }) })
    .click();
  await page
    .locator('.el-select-dropdown:visible')
    .getByRole('option', { name: optionName })
    .click();
}

async function search(student, value) {
  await student.getByRole('searchbox').fill(value);
  const ready = student.waitForResponse(
    (res) => res.url().includes('/api/student/sections?') && res.status() === 200,
  );
  await student.getByRole('button', { name: '查询', exact: true }).click();
  await ready;
}

async function verifyStudent() {
  const page = await login('student', '学生端', '/workspace');
  await search(page, '人机交互系统');
  const cards = page.locator('article.en-card');
  await cards.first().waitFor();
  assert.equal(await cards.count(), 2);
  const texts = await cards.allInnerTexts();
  for (const code of ['25000340', '90213307']) assert.ok(texts.some((text) => text.includes(code)));
  assert.ok(texts.some((text) => text.includes('培养归属') && text.includes('专业核心课程')));
  assert.ok(texts.some((text) => text.includes('培养归属') && text.includes('未匹配当前培养方案')));

  await cards
    .filter({ hasText: '25000340' })
    .getByRole('button', { name: '详情与课表预览' })
    .click();
  const detail = page.getByRole('dialog', { name: '教学班详情与预览' });
  await detail.waitFor();
  assert.ok((await detail.innerText()).includes('专业核心课程'));
  await page.keyboard.press('Escape');
  await detail.waitFor({ state: 'hidden' });
  assert.equal(await page.getByRole('searchbox').inputValue(), '人机交互系统');

  await search(page, '大模型技术基础');
  const course = cards.filter({ hasText: '大模型技术基础' }).first();
  await course.waitFor();
  await course.getByRole('button', { name: '补选', exact: true }).click();
  const confirmation = page.getByRole('dialog', { name: '确认补选' });
  // Send the actual request to PostgreSQL, then discard the response as if the connection closed.
  await page.route('**/api/student/enrollments/*', async (route) => {
    if (route.request().method() !== 'PUT') {
      await route.continue();
      return;
    }
    const stored = await route.fetch();
    assert.ok(stored.ok(), '正式选课应在模拟响应中断前提交');
    await stored.dispose();
    await route.abort('failed');
  });
  await confirmation.getByRole('button', { name: '确认补选', exact: true }).click();
  await page.getByRole('button', { name: '核对正式结果' }).waitFor();
  await page.reload();
  const check = page.getByRole('button', { name: '核对正式结果' });
  await check.waitFor();
  await course.waitFor();
  assert.ok(await course.getByRole('button', { name: '退选', exact: true }).isDisabled());
  await page.unroute('**/api/student/enrollments/*');
  await check.click();
  await page.getByText(/已核对.*当前已正式选入/).waitFor();
  await openPage(page, '正式课表');
  await page.getByRole('heading', { name: /大模型技术基础/ }).waitFor();
  await capture(page, 'student-timetable');

  await openPage(page, '选课工作区');
  await search(page, '大模型技术基础');
  await course.getByRole('button', { name: '退选', exact: true }).click();
  await page
    .getByRole('dialog', { name: '确认退选' })
    .getByRole('button', { name: '确认退选', exact: true })
    .click();
  await page.getByText('大模型技术基础已退选', { exact: true }).waitFor();

  await openPage(page, '培养进度');
  await page.waitForURL(
    (url) => url.pathname.endsWith('/progress') && url.searchParams.get('termId') === '3',
  );
  const core = page
    .locator('article.category-card')
    .filter({ has: page.locator('header h3', { hasText: '专业核心课程' }) })
    .first();
  await core.waitFor();
  assert.ok((await core.innerText()).includes('本学期已在修'));
  assert.ok((await core.innerText()).includes('25000340'));
  const yuedu = page
    .locator('article.category-card')
    .filter({ has: page.locator('header h3', { hasText: '悦读经典计划' }) })
    .first();
  assert.ok((await yuedu.innerText()).includes('已达标'));

  await page.getByRole('button', { name: /暂无对应规则 2 门/ }).click();
  await page
    .getByRole('tabpanel', { name: '已确认修读记录' })
    .getByText(/暂无对应规则/)
    .first()
    .waitFor();
  await page.getByRole('button', { name: '清除筛选' }).click();
  await page.getByRole('tab', { name: '已确认修读记录' }).click();
  await page
    .getByRole('tabpanel', { name: '已确认修读记录' })
    .getByText(/功夫扇/)
    .first()
    .waitFor();
  const recordsText = await page.getByRole('tabpanel', { name: '已确认修读记录' }).innerText();
  assert.match(recordsText, /目录学分\s*0\.75/);
  assert.match(recordsText, /规则认定值\s*1(\.0+)?/);
  assert.match(recordsText, /本次对总学分实际贡献\s*1(\.0+)?/);
  await page.getByRole('tabpanel', { name: '已确认修读记录' }).locator('details').first().click();
  await page
    .getByText(/确认时快照/)
    .first()
    .waitFor();
  await capture(page, 'student-progress');

  await selectOption(page, '当前学期', '2025—2026 第二学期');
  await page.waitForURL((url) => url.searchParams.get('termId') === '2');
  await selectOption(page, '当前学期', '2026—2027 秋季学期');
  await page.waitForURL((url) => url.searchParams.get('termId') === '3');
  await page.setViewportSize({ width: 390, height: 844 });
  await openPage(page, '选课工作区');
  await cards.first().waitFor();
  assert.ok(
    await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth + 1),
    '学生端手机布局超出视口',
  );
  await capture(page, 'student-mobile');
}

async function verifyStaff(role, label, home, sections) {
  const page = await login(role, label, home);
  for (const [name, apiPath] of sections) {
    const response = page.waitForResponse(
      (res) => res.url().includes(apiPath) && res.status() === 200,
    );
    await openPage(page, name);
    await response;
    assert.equal(new URL(page.url()).searchParams.get('termId'), '3');
    await capture(page, role + '-' + new URL(page.url()).pathname.split('/').pop());
  }
  await openPage(page, '操作记录');
  await page.getByRole('button', { name: '查询', exact: true }).click();
  await page.getByRole('button', { name: '上一页' }).waitFor();
}

try {
  await verifyStudent();
  await verifyStaff('teacher', '教师端', '/classes', [
    ['教学变更', '/api/teacher/changes'],
    ['成绩录入', '/api/teacher/results'],
    ['我的教学班', '/api/teacher/sections'],
  ]);
  await verifyStaff('admin', '管理端', '/offerings', [
    ['变更审批', '/api/admin/changes'],
    ['培养与成绩', '/api/admin/'],
    ['开课管理', '/api/admin/sections'],
  ]);
  await pages.student.getByRole('button', { name: '退出登录' }).click();
  await pages.student.waitForURL((url) => url.pathname.endsWith('/login'));
  await pages.teacher.reload();
  await pages.teacher.getByRole('heading', { name: '操作记录' }).waitFor();
  assert.deepEqual(failures, []);
  process.stdout.write(
    '三端登录与学期导航、培养归属与缺口、选退回执核对、真实学分与快照、移动视口和角色退出隔离通过。\n',
  );
} catch (error) {
  for (const [role, page] of Object.entries(pages)) {
    await capture(page, 'failed-' + role);
    process.stderr.write(
      role +
        ' ' +
        page.url() +
        '\n' +
        (await page.locator('body').innerText()).slice(0, 1600) +
        '\n',
    );
  }
  if (failures.length) process.stderr.write(failures.join('\n') + '\n');
  throw error;
} finally {
  await browser.close();
}
