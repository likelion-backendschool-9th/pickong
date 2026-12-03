# Build context: frontend/ (Compose: build.context: ./frontend)
FROM node:24-bookworm-slim AS development
WORKDIR /app
ENV NEXT_TELEMETRY_DISABLED=1

FROM development AS builder
COPY package.json package-lock.json ./
RUN npm ci

COPY . .
# Next.js rewrites are fixed at build time. Use the Compose service address.
ARG API_BASE_URL=http://backend:8080
ARG NEXT_PUBLIC_ADMIN_MEDIA_UPLOAD_ENDPOINT
# 웹 푸시(Firebase) 설정값. 비우면 웹 푸시를 쓰지 않습니다(not-configured, #383). .env*는 이미지에 들어가지 않아 빌드 인자로 넘깁니다.
ARG NEXT_PUBLIC_FIREBASE_API_KEY
ARG NEXT_PUBLIC_FIREBASE_PROJECT_ID
ARG NEXT_PUBLIC_FIREBASE_MESSAGING_SENDER_ID
ARG NEXT_PUBLIC_FIREBASE_APP_ID
ARG NEXT_PUBLIC_FIREBASE_VAPID_KEY
ENV API_BASE_URL=${API_BASE_URL}
ENV NEXT_PUBLIC_ADMIN_MEDIA_UPLOAD_ENDPOINT=${NEXT_PUBLIC_ADMIN_MEDIA_UPLOAD_ENDPOINT}
ENV NEXT_PUBLIC_FIREBASE_API_KEY=${NEXT_PUBLIC_FIREBASE_API_KEY} \
    NEXT_PUBLIC_FIREBASE_PROJECT_ID=${NEXT_PUBLIC_FIREBASE_PROJECT_ID} \
    NEXT_PUBLIC_FIREBASE_MESSAGING_SENDER_ID=${NEXT_PUBLIC_FIREBASE_MESSAGING_SENDER_ID} \
    NEXT_PUBLIC_FIREBASE_APP_ID=${NEXT_PUBLIC_FIREBASE_APP_ID} \
    NEXT_PUBLIC_FIREBASE_VAPID_KEY=${NEXT_PUBLIC_FIREBASE_VAPID_KEY}
RUN npm run test && npm run build

FROM node:24-bookworm-slim AS runner
WORKDIR /app
ENV NODE_ENV=production \
    NEXT_TELEMETRY_DISABLED=1 \
    HOSTNAME=0.0.0.0 \
    PORT=3000

COPY --from=builder --chown=node:node /app/.next/standalone ./
COPY --from=builder --chown=node:node /app/.next/static ./.next/static
COPY --from=builder --chown=node:node /app/public ./public

USER node
EXPOSE 3000
CMD ["node", "server.js"]
