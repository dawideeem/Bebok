FROM node:22-bookworm-slim AS build

WORKDIR /workspace
COPY package.json package-lock.json ./
RUN npm ci
COPY . .
RUN npm run build

FROM node:22-bookworm-slim

ENV NODE_ENV=production
ENV PORT=4200
WORKDIR /app
COPY --from=build --chown=node:node /workspace/dist/frontend ./dist/frontend

USER node
EXPOSE 4200
CMD ["node", "dist/frontend/server/server.mjs"]
