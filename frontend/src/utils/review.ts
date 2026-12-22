/** 掌握度等级与单题证据结果的展示文案与色调。 */

export function masteryLevelText(level: string | null | undefined): string {
  switch (level) {
    case "WEAK":
      return "薄弱";
    case "NEEDS_PRACTICE":
      return "待巩固";
    case "PRELIMINARY":
      return "初步掌握";
    case "MASTERED":
      return "已掌握";
    default:
      return "未考察";
  }
}

/** 色调 class 后缀：unknown / weak / practice / preliminary / mastered。 */
export function masteryLevelTone(level: string | null | undefined): string {
  switch (level) {
    case "WEAK":
      return "weak";
    case "NEEDS_PRACTICE":
      return "practice";
    case "PRELIMINARY":
      return "preliminary";
    case "MASTERED":
      return "mastered";
    default:
      return "unknown";
  }
}

export function assessmentOutcomeText(outcome: string | null | undefined): string {
  switch (outcome) {
    case "STRONG_PASS":
      return "掌握扎实";
    case "PASS":
      return "基本掌握";
    case "PARTIAL":
      return "部分掌握";
    case "FAIL":
      return "薄弱";
    default:
      return "未计入";
  }
}

export function assessmentOutcomeTone(outcome: string | null | undefined): string {
  switch (outcome) {
    case "STRONG_PASS":
      return "mastered";
    case "PASS":
      return "preliminary";
    case "PARTIAL":
      return "practice";
    case "FAIL":
      return "weak";
    default:
      return "unknown";
  }
}

/** 命中率展示：0.75 → 75%；null → 暂无。 */
export function hitRateText(rate: number | null | undefined): string {
  if (rate === null || rate === undefined) {
    return "暂无";
  }
  return `${Math.round(rate * 100)}%`;
}