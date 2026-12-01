import { fileURLToPath, URL } from 'node:url';
import vue from '@vitejs/plugin-vue';
import { defineConfig } from 'vitest/config';

export default defineConfig({
  plugins: [vue()],
  resolve: {
    alias: {
      '@cms/shared/styles/theme.css': fileURLToPath(
        new URL('./packages/shared/src/styles/theme.css', import.meta.url),
      ),
      '@cms/shared/activity': fileURLToPath(
        new URL('./packages/shared/src/components/ActivityView.vue', import.meta.url),
      ),
      '@cms/shared/teaching/catalog': fileURLToPath(
        new URL('./packages/shared/src/teaching/catalog.ts', import.meta.url),
      ),
      '@cms/shared/teaching/useTeaching': fileURLToPath(
        new URL('./packages/shared/src/teaching/useTeaching.ts', import.meta.url),
      ),
      '@cms/shared/teaching/panel.css': fileURLToPath(
        new URL('./packages/shared/src/teaching/TeachingPanel.css', import.meta.url),
      ),
      '@cms/shared/teaching': fileURLToPath(
        new URL('./packages/shared/src/teaching/ChangeView.vue', import.meta.url),
      ),
      '@cms/shared/progress': fileURLToPath(
        new URL('./packages/shared/src/progress/index.ts', import.meta.url),
      ),
      '@cms/shared': fileURLToPath(new URL('./packages/shared/src/index.ts', import.meta.url)),
      vue: fileURLToPath(new URL('./packages/shared/node_modules/vue', import.meta.url)),
      'vue-router': fileURLToPath(
        new URL('./packages/shared/node_modules/vue-router', import.meta.url),
      ),
      'element-plus': fileURLToPath(
        new URL('./packages/shared/node_modules/element-plus', import.meta.url),
      ),
      '@element-plus/icons-vue': fileURLToPath(
        new URL('./packages/shared/node_modules/@element-plus/icons-vue', import.meta.url),
      ),
      pinia: fileURLToPath(new URL('./packages/shared/node_modules/pinia', import.meta.url)),
      axios: fileURLToPath(new URL('./packages/shared/node_modules/axios', import.meta.url)),
    },
  },
  test: {
    environment: 'happy-dom',
    server: {
      deps: {
        inline: ['element-plus'],
      },
    },
  },
});
