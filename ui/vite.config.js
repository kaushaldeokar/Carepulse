import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

// The browser only talks to /api; Vite forwards it to the backend, so no CORS setup is needed.
// Backend elsewhere? VITE_API_TARGET=http://localhost:8088 npm run dev
const proxy = {
  '/api': { target: process.env.VITE_API_TARGET || 'http://localhost:8080', changeOrigin: true },
};

export default defineConfig({
  plugins: [react()],
  server: { port: 5173, proxy },
  preview: { port: 5173, proxy },
});
