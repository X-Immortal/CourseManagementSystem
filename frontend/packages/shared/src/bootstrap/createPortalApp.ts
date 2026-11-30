import { createApp } from 'vue';
import { createPinia } from 'pinia';
import { ElLoading } from 'element-plus';
import type { Router } from 'vue-router';
import 'element-plus/dist/index.css';
import '../styles/theme.css';
import PortalRoot from './PortalRoot.vue';

export function mountPortalApp(router: Router): void {
  createApp(PortalRoot).use(createPinia()).use(ElLoading).use(router).mount('#app');
}
