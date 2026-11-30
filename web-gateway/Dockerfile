FROM node:20-alpine AS build

WORKDIR /app

COPY package*.json ./

RUN npm ci

COPY . .

ENV GENERATE_SOURCEMAP=false

RUN npm run build

FROM nginx:alpine

RUN addgroup -S appgroup && adduser -S appuser -G appgroup \
    && sed -i '/^user /d; s@^pid .*;@pid /tmp/nginx.pid;@' /etc/nginx/nginx.conf \
    && chown -R appuser:appgroup /var/cache/nginx /usr/share/nginx/html

COPY nginx.conf /etc/nginx/conf.d/default.conf

COPY --from=build /app/build /usr/share/nginx/html

USER appuser

HEALTHCHECK --interval=10s --timeout=5s --retries=5 \
    CMD wget -q --spider http://127.0.0.1:3000/ || exit 1

EXPOSE 3000

CMD ["nginx", "-g", "daemon off;"]
