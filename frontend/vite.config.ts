import react from '@vitejs/plugin-react'
import { defineConfig, type Plugin } from 'vite'

const API_PROXY = {
  '/api': { target: 'http://127.0.0.1:8080' },
}

/** Locks the production build down: no inline scripts or styles, same-origin requests only. */
const PRODUCTION_CSP = [
  "default-src 'none'",
  "script-src 'self'",
  "style-src 'self'",
  "img-src 'self' data:",
  "connect-src 'self'",
  "base-uri 'none'",
  "form-action 'none'",
].join('; ')

function contentSecurityPolicy(): Plugin {
  return {
    name: 'content-security-policy',
    apply: 'build',
    transformIndexHtml: {
      order: 'post',
      handler: (html) =>
        html.replace(
          '</title>',
          `</title>\n    <meta http-equiv="Content-Security-Policy" content="${PRODUCTION_CSP}" />`,
        ),
    },
  }
}

export default defineConfig({
  plugins: [react(), contentSecurityPolicy()],
  server: {
    host: '127.0.0.1', // never expose the dev server to the network (see CVE-2026-140097)
    port: 5173,
    strictPort: true,
    proxy: API_PROXY,
  },
  preview: {
    host: '127.0.0.1',
    port: 4173,
    strictPort: true,
    proxy: API_PROXY,
  },
  build: {
    target: 'es2022',
    sourcemap: false,
  },
})