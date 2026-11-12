import { defineConfig, loadEnv } from "vite";
import { readFileSync } from "node:fs";
import react from "@vitejs/plugin-react";

export default defineConfig(({mode}) => {
  const env=loadEnv(mode,process.cwd(), "VITE_");
  let config: {webKey?:string;securityJsCode?:string}={};
  try { config=JSON.parse(readFileSync(new URL('./amap.config.json',import.meta.url),'utf8').replace(/^\uFEFF/,'')); } catch { /* Optional local configuration. */ }
  return {
  define: {
    'import.meta.env.VITE_AMAP_WEB_KEY': JSON.stringify(env.VITE_AMAP_WEB_KEY?.trim() || config.webKey || ''),
    'import.meta.env.VITE_AMAP_SECURITY_JS_CODE': JSON.stringify(env.VITE_AMAP_SECURITY_JS_CODE?.trim() || config.securityJsCode || '')
  },
  plugins: [react()],
  publicDir: "public",
  server: {
    port: 5173,
    proxy: {
      "/api": {
        target: process.env.VITE_API_PROXY_TARGET || "http://127.0.0.1:8080",
        changeOrigin: true
      }
    }
  }
};
});
