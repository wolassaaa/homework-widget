'use strict';
// Every word the iPad widget shows. Chinese when the system language is Chinese (any region or script), English otherwise.
// Same texts as Android core/Strings.kt and Windows Core/Strings.cs.

function make(zh) {
  const t = (chinese, english) => (zh ? chinese : english);
  return {
    // remaining time (pills)
    minutes: n => t(`${n} 分钟`, `${n} min`),
    hours: n => t(`${n} 小时`, `${n} h`),
    days: n => t(`${n} 天`, `${n} d`),
    daysHours: (d, h) => t(`${d} 天 ${h} 时`, `${d} d ${h} h`),
    overdue: span => t(`已过期 ${span}`, `${span} overdue`),
    noDate: t('未定', 'No date'),
    bucket: code => (zh
      ? { overdue: '已过期', today: '今天', week: '本周' }[code] || '之后'
      : { overdue: 'Overdue', today: 'Today', week: 'This week' }[code] || 'Later'),
    // rows
    exam: t('考试', 'Exam'),
    statusUnknown: t('状态未知', 'Status unknown'),
    dataFrom: clock => t(`${clock} 的数据`, `Data from ${clock}`),
    // widget
    widgetTitle: t('作业', 'Homework'),
    toHandIn: t('项没交', 'to hand in'),
    dueNext: t('最近截止', 'Due next'),
    moreLeft: n => t(`还有 ${n} 项没交`, `${n} more to hand in`),
    moreItems: n => t(`还有 ${n} 项`, `${n} more`),
    totalLeft: n => t(`共 ${n} 项没交`, `${n} to hand in`),
    onlyThisOne: t('只剩这一项', 'Only this one left'),
    noToken: t('在 Scriptable 里运行本脚本，\n粘贴 Moodle 令牌', 'Run this script in Scriptable\nto paste a Moodle token'),
    tokenInvalid: t('令牌失效\n在 Scriptable 里运行本脚本重新粘贴', 'Token expired\nRun this script in Scriptable to paste a new one'),
    allDone: t('都交完了', 'All handed in'),
    loading: t('正在读取…', 'Loading…'),
    // app menus
    pasteTitle: t('粘贴 Moodle 令牌', 'Paste Moodle token'),
    pasteHelp: t(
      '电脑上打开 Moodle → 右上角头像 → 偏好设置 → 安全密钥，复制 "Moodle mobile web service" 那一行的密钥。',
      'On a computer, open Moodle → avatar (top right) → Preferences → Security keys, and copy the key on the "Moodle mobile web service" row.',
    ),
    tokenField: t('令牌', 'Token'),
    save: t('保存', 'Save'),
    cancel: t('取消', 'Cancel'),
    menuTitle: t('作业小组件', 'Homework Widget'),
    menuStatus: (setAt, lastOkAt, invalidAt) => t(
      `令牌：已保存\n开始使用 ${setAt}\n最近成功 ${lastOkAt}\n失效 ${invalidAt || '未失效'}`,
      `Token: saved\nFirst used ${setAt}\nLast success ${lastOkAt}\nExpired ${invalidAt || 'not yet'}`,
    ),
    refreshPreview: t('立即刷新并预览', 'Refresh now and preview'),
    pasteAgain: t('重新粘贴令牌', 'Paste a new token'),
    clearToken: t('清除令牌', 'Remove token'),
    close: t('关闭', 'Close'),
    tokenInvalidTitle: t('令牌失效了', 'Token expired'),
    tokenInvalidBody: t('请重新粘贴令牌。', 'Please paste a new token.'),
    offlineTitle: t('这次没连上 Moodle', "Couldn't reach Moodle"),
    offlineBody: t('显示的是上次的数据。', 'Showing the last data.'),
    ok: t('好', 'OK'),
  };
}

const CHINESE = make(true);
const ENGLISH = make(false);

/** BCP 47 tag (or Apple's zh_CN style) of the system language. */
function forLanguage(tag) {
  return typeof tag === 'string' && tag.toLowerCase().startsWith('zh') ? CHINESE : ENGLISH;
}

module.exports = { forLanguage, CHINESE, ENGLISH };
