FROM node:24-alpine AS ui
WORKDIR /ui
COPY web/package*.json ./
RUN npm ci
COPY web/ ./
RUN npm run build
FROM python:3.12-slim
WORKDIR /app
COPY backend/requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt
COPY backend /app/backend
COPY models.json .
COPY --from=ui /ui/dist /app/web/dist
RUN useradd --system dispatch
USER dispatch
EXPOSE 18765
CMD ["python","-m","uvicorn","backend.main:app","--host","0.0.0.0","--port","18765"]
