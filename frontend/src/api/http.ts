const API_BASE_URL = import.meta.env.VITE_API_BASE_URL ?? "/api/v1";

export class ApiError extends Error {
  constructor(
    readonly status: number,
    message: string,
  ) {
    super(message);
    this.name = "ApiError";
  }
}

function readCookie(name: string): string | null {
  const target = `${name}=`;
  for (const part of document.cookie.split(";")) {
    const trimmed = part.trim();
    if (trimmed.startsWith(target)) {
      return decodeURIComponent(trimmed.slice(target.length));
    }
  }
  return null;
}

/**
 * Spring Security 的 CookieCsrfTokenRepository 会下发 XSRF-TOKEN Cookie，
 * 写操作需要把它回传到 X-XSRF-TOKEN 请求头。
 */
function csrfHeaders(): Record<string, string> {
  const token = readCookie("XSRF-TOKEN");
  return token ? { "X-XSRF-TOKEN": token } : {};
}

async function errorFromResponse(response: Response): Promise<ApiError> {
  let detail = `请求失败（${response.status}）`;
  try {
    const body = (await response.json()) as { detail?: unknown };
    if (typeof body.detail === "string" && body.detail.trim()) {
      detail = body.detail;
    }
  } catch {
    // 非 JSON 响应保持通用提示
  }
  return new ApiError(response.status, detail);
}

async function request<T>(method: string, path: string, body?: unknown): Promise<T> {
  const headers: Record<string, string> = { ...csrfHeaders() };
  if (body !== undefined) {
    headers["Content-Type"] = "application/json";
  }

  const response = await fetch(`${API_BASE_URL}${path}`, {
    method,
    credentials: "same-origin",
    headers,
    body: body === undefined ? undefined : JSON.stringify(body),
  });

  if (!response.ok) {
    if (response.status === 401) {
      throw new ApiError(401, "未登录或登录已过期");
    }
    throw await errorFromResponse(response);
  }
  if (response.status === 204 || response.headers.get("content-length") === "0") {
    return undefined as T;
  }
  return (await response.json()) as T;
}

/**
 * 登录由 Spring Security 的表单登录过滤器处理，使用 application/x-www-form-urlencoded 提交。
 */
async function login(email: string, password: string): Promise<void> {
  const params = new URLSearchParams({ email, password });
  const response = await fetch(`${API_BASE_URL}/auth/login`, {
    method: "POST",
    credentials: "same-origin",
    headers: {
      "Content-Type": "application/x-www-form-urlencoded",
      ...csrfHeaders(),
    },
    body: params.toString(),
  });
  if (!response.ok) {
    throw await errorFromResponse(response);
  }
}

async function upload<T>(path: string, formData: FormData): Promise<T> {
  // 不手动设置 Content-Type，让浏览器自动生成带 boundary 的 multipart 头。
  const response = await fetch(`${API_BASE_URL}${path}`, {
    method: "POST",
    credentials: "same-origin",
    headers: { ...csrfHeaders() },
    body: formData,
  });
  if (!response.ok) {
    throw await errorFromResponse(response);
  }
  if (response.status === 204) {
    return undefined as T;
  }
  return (await response.json()) as T;
}

/**
 * 把一段 SSE 文本块解析成事件名与 data。
 * 后端格式：event:message / data:{...} / 空行。
 */
function emitSseBlock<T>(block: string, onEvent: (event: string, data: T) => void): void {
  let event = "message";
  const dataLines: string[] = [];
  for (const rawLine of block.split("\n")) {
    if (!rawLine || rawLine.startsWith(":")) {
      continue;
    }
    const colon = rawLine.indexOf(":");
    const field = colon === -1 ? rawLine : rawLine.slice(0, colon);
    let value = colon === -1 ? "" : rawLine.slice(colon + 1);
    if (value.startsWith(" ")) {
      value = value.slice(1);
    }
    if (field === "event") {
      event = value;
    } else if (field === "data") {
      dataLines.push(value);
    }
  }
  if (dataLines.length === 0) {
    return;
  }
  const raw = dataLines.join("\n");
  let data: unknown = raw;
  try {
    data = JSON.parse(raw);
  } catch {
    // 非 JSON 的 data 原样交给调用方
  }
  onEvent(event, data as T);
}

/**
 * POST 一个以 text/event-stream 返回的接口（用于模拟面试提交回答）。
 * 前端用 fetch + ReadableStream 读取，而不是 EventSource（EventSource 只支持 GET）。
 */
async function streamPost<T = unknown>(
  path: string,
  body: unknown,
  onEvent: (event: string, data: T) => void,
  signal?: AbortSignal,
): Promise<void> {
  const response = await fetch(`${API_BASE_URL}${path}`, {
    method: "POST",
    credentials: "same-origin",
    headers: {
      ...csrfHeaders(),
      "Content-Type": "application/json",
      Accept: "text/event-stream",
    },
    body: JSON.stringify(body),
    signal,
  });
  if (!response.ok) {
    if (response.status === 401) {
      throw new ApiError(401, "未登录或登录已过期");
    }
    throw await errorFromResponse(response);
  }
  if (!response.body) {
    const text = await response.text();
    for (const block of text.replace(/\r\n/g, "\n").split("\n\n")) {
      if (block.trim()) {
        emitSseBlock(block, onEvent);
      }
    }
    return;
  }
  const reader = response.body.getReader();
  const decoder = new TextDecoder();
  let buffer = "";
  try {
    while (true) {
      const { done, value } = await reader.read();
      if (done) {
        break;
      }
      buffer += decoder.decode(value, { stream: true });
      buffer = buffer.replace(/\r\n/g, "\n");
      let boundary = buffer.indexOf("\n\n");
      while (boundary !== -1) {
        const block = buffer.slice(0, boundary);
        buffer = buffer.slice(boundary + 2);
        if (block.trim()) {
          emitSseBlock(block, onEvent);
        }
        boundary = buffer.indexOf("\n\n");
      }
    }
    buffer += decoder.decode();
    buffer = buffer.replace(/\r\n/g, "\n");
    if (buffer.trim()) {
      emitSseBlock(buffer, onEvent);
    }
  } finally {
    reader.releaseLock();
  }
}
export const api = {
  get: <T>(path: string) => request<T>("GET", path),
  post: <T>(path: string, body?: unknown) => request<T>("POST", path, body),
  put: <T>(path: string, body?: unknown) => request<T>("PUT", path, body),
  delete: <T>(path: string) => request<T>("DELETE", path),
  upload,
  streamPost,
  login,
};
