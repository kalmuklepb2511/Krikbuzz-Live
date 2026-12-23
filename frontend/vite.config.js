import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

// `npm run build` writes straight into Spring Boot's static folder, so `mvn spring-boot:run` serves the React app.
// `npm run dev` runs on :5173 and proxies the API and WebSocket to the backend on :8080.
export default defineConfig({
  plugins: [react()],
  build: { outDir: '../src/main/resources/static', emptyOutDir: true },
  server: { port: 5173, proxy: { '/api': 'http://localhost:8080', '/ws': { target: 'ws://localhost:8080', ws: true } } },
  test: { environment: 'node' },
});
