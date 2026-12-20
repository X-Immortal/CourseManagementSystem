import type { AxiosInstance } from 'axios';

export const activityLabels = {
  ENROLL: '正式选课',
  DROP: '正式退课',
  ADMIN_CANCEL_SECTION_DROP: '停开撤销选课',
  CREATE_TERM: '新增学期',
  UPDATE_TERM: '调整学期轮次',
  CREATE_COURSE: '新增课程',
  UPDATE_COURSE: '修改课程',
  CREATE_SECTION: '新建教学班',
  UPDATE_SECTION: '修改开课设置',
  PUBLISH_SECTION: '发布开课',
  CLOSE_SECTION: '结束选课',
  CANCEL_SECTION: '停开教学班',
  UPDATE_CONTENT: '更新教学内容',
  REQUEST_CHANGE: '申请教学变更',
  PUBLISH_CHANGE: '直接发布教学变更',
  APPROVE_CHANGE: '批准教学变更',
  REJECT_CHANGE: '驳回教学变更',
  PUBLISH_PROGRAM: '发布方案',
  BIND_PROGRAM: '绑定培养方案',
  SAVE_RESULT: '暂存成绩',
  SUBMIT_RESULT: '提交成绩',
  RETURN_RESULT: '退回成绩',
  CONFIRM_RESULT: '确认成绩',
  REGISTER_RESULT: '登记修读成绩',
  CORRECT_RESULT: '更正成绩',
  REGISTER_ACCOUNT: '学生注册账号',
  UPDATE_PROFILE: '更新个人资料',
  CHANGE_EMAIL: '更换绑定邮箱',
  CHANGE_PASSWORD: '修改登录密码',
  RESET_PASSWORD_BY_EMAIL: '邮箱重置密码',
  REVOKE_SESSIONS: '注销其他会话',
  ADMIN_CREATE_ACCOUNT: '管理员新建账号',
  ADMIN_UPDATE_ACCOUNT: '管理员编辑账号',
  ADMIN_RESET_PASSWORD: '管理员重置密码',
  ADMIN_TOGGLE_ACCOUNT_STATUS: '管理员变更账号状态',
};
export type ActivityAction = keyof typeof activityLabels;

export interface Activity {
  id: number;
  occurredAt: string;
  action: ActivityAction;
  actorName: string;
  studentName: string | null;
  courseCode: string | null;
  courseName: string | null;
  classCode: string | null;
  detail: string;
}

export async function listActivities(
  api: AxiosInstance,
  params: {
    termId: number | null;
    page: number;
    search: string;
    action?: ActivityAction;
  },
) {
  return (await api.get<{ entries: Activity[]; hasMore: boolean }>('/activity', { params })).data;
}
