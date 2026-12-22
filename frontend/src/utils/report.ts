export function reportStatusText(status: string | null | undefined): string {
  switch (status) {
    case "PENDING":
      return "等待生成";
    case "GENERATING":
      return "生成中";
    case "SUCCEEDED":
      return "已生成";
    case "FAILED":
      return "生成失败";
    default:
      return status || "未生成";
  }
}

export function reportStatusHint(status: string | null | undefined): string {
  switch (status) {
    case "PENDING":
      return "报告任务已排队，生成完成后会显示完整内容。";
    case "GENERATING":
      return "正在逐题分析并汇总，页面会自动刷新。";
    case "SUCCEEDED":
      return "报告已生成，内容只基于本场面试的实际回答。";
    case "FAILED":
      return "报告生成失败，可以点击「重新生成」重试，面试记录不会丢失。";
    default:
      return "还没有生成报告，进入报告页可以触发生成。";
  }
}

/**
 * 技术维度分数的展示文案：证据不足时显示「暂无法判断」而不是低分。
 */
export function reportScoreText(score: number | null | undefined): string {
  if (score === null || score === undefined) {
    return "暂无法判断";
  }
  return `${score} 分`;
}
