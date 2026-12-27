/// <reference types="vitest" />
import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

// Dev mode in Docker points the proxy at the api container, and needs polling to see edits on a mounted folder.
// No VITE_ prefix on purpose: Vite hands VITE_ variables to browser code, and these are for the dev server only.
const apiTarget = process.env.API_TARGET || 'http://localhost:8080';
const usePolling = process.env.CHOKIDAR_USEPOLLING === 'true';
const proxy = { '/api': apiTarget };

export default defineConfig({
  plugins: [react()],
  server: { port: 5173, proxy, ...(usePolling && { watch: { usePolling: true } }) },
  preview: { port: 4173, proxy },
  // Small fonts must stay files: the security policy blocks data: fonts.
  build: { assetsInlineLimit: 0 },
  // css: true lets the theme test read the CSS files.
  test: { css: true, environment: 'jsdom', globals: true, setupFiles: ['src/test-setup.ts'] },
});
