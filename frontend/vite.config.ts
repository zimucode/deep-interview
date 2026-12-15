import { fileURLToPath, URL } from "node:url";

import vue from "@vitejs/plugin-vue";
import { defineConfig } from "vite";

export default defineConfig({
  plugins: [vue()],
  resolve: {
    alias: {
      "@": fileURLToPath(new URL("./src", import.meta.url)),
    },
  },
  server: {
    port: 3000,
    proxy: {
      // Spring Boot 后端地址。开发时前后端同源，登录 Cookie 与 CSRF 令牌无需额外处理。
      "/api": {
        target: "http://localhost:8080",
        changeOrigin: false,
      },
      "/actuator": {
        target: "http://localhost:8080",
        changeOrigin: false,
      },
    },
  },
});
