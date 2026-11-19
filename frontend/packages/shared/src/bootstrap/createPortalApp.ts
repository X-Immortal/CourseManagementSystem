import { createApp, type Component } from 'vue';
import { createPinia } from 'pinia';
import ElementPlus from 'element-plus';
import zhCn from 'element-plus/es/locale/lang/zh-cn.mjs';
import 'element-plus/dist/index.css';
import '../styles/theme.css';
import type { Router } from 'vue-router';

export interface MountPortalAppOptions {
  rootComponent: Component;
  router: Router;
  mountTarget?: string;
}

export function mountPortalApp(options: MountPortalAppOptions): void {
  const app = createApp(options.rootComponent);
  app.use(createPinia());
  app.use(ElementPlus, { locale: zhCn });
  app.use(options.router);
  app.mount(options.mountTarget ?? '#app');
}
