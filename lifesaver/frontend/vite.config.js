import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'

// https://vite.dev/config/
export default defineConfig({
  plugins: [react()],
  server: {
    // Tells Vite to proxy requests starting with /api to Spring Boot
    proxy: {
      '/api': 'http://localhost:8080'
    }
  }
})
