FROM node:24-alpine AS build
WORKDIR /source
COPY package.json pnpm-lock.yaml pnpm-workspace.yaml ./
COPY apps/admin/package.json apps/admin/
COPY apps/student/package.json apps/student/
COPY apps/teacher/package.json apps/teacher/
COPY packages/shared/package.json packages/shared/
RUN corepack enable && corepack pnpm install --frozen-lockfile
COPY . .
RUN corepack pnpm build

FROM nginx:stable-alpine
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /source/apps/student/dist /usr/share/nginx/html/student
COPY --from=build /source/apps/teacher/dist /usr/share/nginx/html/teacher
COPY --from=build /source/apps/admin/dist /usr/share/nginx/html/admin
