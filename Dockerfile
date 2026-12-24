# Build on the development machine with `npm run build` first.
FROM node:22-bookworm-slim
WORKDIR /app
COPY package.json package-lock.json ./
RUN npm ci --omit=dev && npm cache clean --force
COPY dist ./dist
RUN mkdir -p data artifacts && chown -R node:node /app
USER node
ENV NODE_ENV=production HOST=0.0.0.0 PORT=18340 DATA_DIR=/app/data
EXPOSE 18340
HEALTHCHECK --interval=30s --timeout=5s --start-period=10s CMD node -e "fetch('http://127.0.0.1:18340/api/v1/health').then(r=>process.exit(r.ok?0:1)).catch(()=>process.exit(1))"
CMD ["node", "dist/server/main.js"]
