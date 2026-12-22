import { ref } from "vue";
import { defineStore } from "pinia";

export interface ConfirmDialogOptions {
  /** 标题，一句话说明要做什么。 */
  title: string;
  /** 正文，支持用换行符分段。 */
  message?: string;
  /** 确认按钮文案，默认「确认」。 */
  confirmText?: string;
  /** 取消按钮文案，默认「取消」。 */
  cancelText?: string;
  /** 危险操作（删除、不可恢复）时确认按钮用红色。 */
  danger?: boolean;
}

interface PendingDialog {
  options: Required<Omit<ConfirmDialogOptions, "message">> & { message: string };
  resolve: (ok: boolean) => void;
}

/**
 * 全局确认弹窗。用法：
 *   const ok = await confirmDialog.open({ title: "删除记录？", message: "删除后不可恢复。", danger: true });
 * 替代浏览器原生 window.confirm，保证全站弹窗风格一致。
 */
export const useConfirmDialogStore = defineStore("confirmDialog", () => {
  const current = ref<PendingDialog | null>(null);

  async function open(options: ConfirmDialogOptions): Promise<boolean> {
    // 同一时刻只保留一个弹窗，后到的请求直接视为取消，避免 resolver 悬挂。
    if (current.value) {
      current.value.resolve(false);
    }
    return new Promise<boolean>((resolve) => {
      current.value = {
        options: {
          title: options.title,
          message: options.message ?? "",
          confirmText: options.confirmText ?? "确认",
          cancelText: options.cancelText ?? "取消",
          danger: options.danger ?? false,
        },
        resolve,
      };
    });
  }

  function settle(ok: boolean): void {
    const pending = current.value;
    current.value = null;
    pending?.resolve(ok);
  }

  function cancel(): void {
    settle(false);
  }

  function confirm(): void {
    settle(true);
  }

  return { current, open, cancel, confirm };
});
