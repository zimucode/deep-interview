/**
 * 个人模型接入的预置供应商目录（与后端 AiProviderCatalog 保持一致）。
 *
 * 图标使用首字母彩色圆角块，不引入品牌图片或图标库。
 */
export interface AiProviderPreset {
  code: string;
  name: string;
  defaultBaseUrl: string;
  initial: string;
  color: string;
}

export const AI_PROVIDER_PRESETS: readonly AiProviderPreset[] = [
  {
    code: "DEEPSEEK",
    name: "DeepSeek",
    defaultBaseUrl: "https://api.deepseek.com",
    initial: "D",
    color: "#4d6bfe",
  },
  {
    code: "QWEN",
    name: "Qwen（阿里百炼）",
    defaultBaseUrl: "https://dashscope.aliyuncs.com/compatible-mode/v1",
    initial: "Q",
    color: "#6e56cf",
  },
  {
    code: "OPENAI",
    name: "OpenAI",
    defaultBaseUrl: "https://api.openai.com/v1",
    initial: "O",
    color: "#10a37f",
  },
  {
    code: "KIMI",
    name: "Kimi（月之暗面）",
    defaultBaseUrl: "https://api.moonshot.cn/v1",
    initial: "K",
    color: "#1f2937",
  },
  {
    code: "GLM",
    name: "智谱 GLM",
    defaultBaseUrl: "https://open.bigmodel.cn/api/paas/v4",
    initial: "G",
    color: "#2563eb",
  },
  {
    code: "MINIMAX",
    name: "MiniMax",
    defaultBaseUrl: "https://api.minimaxi.com/v1",
    initial: "M",
    color: "#e5484d",
  },
  {
    code: "MIMO",
    name: "小米 MiMo",
    defaultBaseUrl: "",
    initial: "M",
    color: "#f97316",
  },
  {
    code: "CUSTOM",
    name: "自定义提供商",
    defaultBaseUrl: "",
    initial: "C",
    color: "#64748b",
  },
];

export function findAiProviderPreset(code: string): AiProviderPreset | undefined {
  return AI_PROVIDER_PRESETS.find((preset) => preset.code === code);
}

export function aiProviderName(code: string): string {
  return findAiProviderPreset(code)?.name ?? code;
}
