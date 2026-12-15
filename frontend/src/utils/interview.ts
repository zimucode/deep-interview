export function interviewStatusText(status: string | null | undefined): string {
  switch (status) {
    case "CREATED":
      return "生成计划中";
    case "PLAN_READY":
      return "计划已就绪";
    case "PLAN_FAILED":
      return "计划生成失败";
    case "IN_PROGRESS":
      return "面试中";
    case "FINISHED":
      return "已结束";
    case "ABORTED":
      return "已中止";
    default:
      return status || "未知";
  }
}

export function interviewPhaseText(phase: string | null | undefined): string {
  switch (phase) {
    case "OPENING":
      return "开场";
    case "RESUME":
      return "简历项目";
    case "TECHNICAL":
      return "技术基础";
    case "SCENARIO":
      return "场景 / 综合";
    case "CLOSING":
      return "收尾";
    default:
      return phase || "—";
  }
}

export function interviewEndReasonText(reason: string | null | undefined): string {
  switch (reason) {
    case "QUESTIONS_DONE":
      return "全部题目已完成";
    case "USER_ENDED":
      return "你主动结束了面试";
    case "CONDUCT_END":
      return "因严重不当行为提前结束";
    case "ERROR":
      return "面试因异常提前结束";
    default:
      return reason || "面试已结束";
  }
}

export function interviewTurnLabel(role: string, turnType: string): string {
  if (role === "CANDIDATE") {
    return "我的回答";
  }
  if (role === "SYSTEM") {
    return "系统";
  }
  switch (turnType) {
    case "OPENING":
      return "开场";
    case "QUESTION":
      return "面试官";
    case "FOLLOW_UP":
      return "面试官 · 追问";
    case "HINT":
      return "提示";
    case "REMINDER":
      return "提醒";
    case "CLOSING":
      return "结束语";
    default:
      return "面试官";
  }
}

/**
 * 把秒数格式化为 mm:ss（超过一小时为 hh:mm:ss）。
 */
export function formatElapsed(seconds: number | null | undefined): string {
  if (seconds === null || seconds === undefined) {
    return "—";
  }
  const total = Math.max(0, Math.floor(seconds));
  const hours = Math.floor(total / 3600);
  const minutes = Math.floor((total % 3600) / 60);
  const secs = total % 60;
  const mm = String(minutes).padStart(2, "0");
  const ss = String(secs).padStart(2, "0");
  return hours > 0 ? `${String(hours).padStart(2, "0")}:${mm}:${ss}` : `${mm}:${ss}`;
}

export function formatDateTime(value: string | null | undefined): string {
  if (!value) {
    return "—";
  }
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) {
    return value;
  }
  return date.toLocaleString("zh-CN", { hour12: false });
}
