import { mountPortalApp } from '@cms/shared';
import App from './App.vue';
import { router } from './router';

mountPortalApp({
  rootComponent: App,
  router,
});
