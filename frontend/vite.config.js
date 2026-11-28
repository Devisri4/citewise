import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

// In development the page calls /api on its own address and Vite forwards it to the
// Spring Boot backend on port 8080, so no CORS setup is needed locally.
export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    proxy: {
      '/api': 'http://localhost:8080',
      '/actuator': 'http://localhost:8080',
    },
  },
  test: {
    environment: 'jsdom',
    setupFiles: './src/test/setup.js',
  },
});
