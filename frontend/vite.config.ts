/// <reference types="vitest" />
import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

export default defineConfig({
  plugins: [react()],
  server: { port: 5173, proxy: { '/api': 'http://localhost:8080' } },
  preview: { port: 4173, proxy: { '/api': 'http://localhost:8080' } },
  // Small fonts must stay files: the security policy blocks data: fonts.
  build: { assetsInlineLimit: 0 },
  // css: true lets the theme test read the CSS files.
  test: { css: true, environment: 'jsdom', globals: true, setupFiles: ['src/test-setup.ts'] },
});
